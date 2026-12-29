package app.cuelens.engine.camera

import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
import android.media.MediaCodecInfo.VideoCapabilities.PerformancePoint
import android.media.MediaCodecList
import android.media.MediaFormat
import android.util.Range
import android.util.Size
import androidx.camera.camera2.interop.cameraCharacteristics
import androidx.camera.camera2.interop.cameraId
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.DynamicRange
import androidx.camera.core.MirrorMode
import androidx.camera.core.ViewPort
import androidx.camera.core.Preview
import androidx.camera.core.SessionConfig
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.VideoCapture
import app.cuelens.domain.FrameRate
import app.cuelens.domain.VideoCodec
import app.cuelens.domain.VideoMode
import app.cuelens.domain.VideoPolicy
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

data class Lens(
    val id: String,
    val front: Boolean,
    val sizes: List<Size>,
    val rates: List<FrameRate>,
    val modes: List<VideoMode>,
    val canFocus: Boolean,
)

data class Encoder(val codec: VideoCodec, val name: String, val hardware: Boolean, val preferred: Boolean = false)

data class Catalog(
    val lenses: List<Lens>,
    val encoders: List<Encoder>,
    val audioAvailable: Boolean,
    val incomplete: Boolean,
)

private val tiers = listOf(
    Quality.UHD to Size(3840, 2160),
    Quality.QHD to Size(2560, 1440),
    Quality.FHD to Size(1920, 1080),
    Quality.HD to Size(1280, 720),
    Quality.SD to Size(720, 480),
    Quality.SD to Size(640, 480),
)

internal class Streams(quality: Quality, codec: VideoCodec, bitrate: Int) {
    val preview = Preview.Builder().setResolutionSelector(
        ResolutionSelector.Builder()
            .setAspectRatioStrategy(if (quality == Quality.SD) AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
                else AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
            .build(),
    ).build()
    val video = VideoCapture.Builder(
        Recorder.Builder()
            .setQualitySelector(QualitySelector.from(quality))
            .setVideoMimeType(codec.mime)
            .setAudioMimeType(MediaFormat.MIMETYPE_AUDIO_AAC)
            .setTargetAudioEncodingBitRate(VideoMode.AUDIO_BITRATE)
            .setTargetVideoEncodingBitRate(bitrate)
            .build(),
    ).setDynamicRange(DynamicRange.SDR).setMirrorMode(MirrorMode.MIRROR_MODE_OFF).build()

    constructor(mode: VideoMode) : this(
        tiers.single { it.second == Size(mode.width, mode.height) }.first,
        mode.codec, mode.bitrate,
    )

    fun session(rate: FrameRate? = null, viewport: ViewPort? = null): SessionConfig =
        SessionConfig.Builder(preview, video).apply {
            if (viewport != null) setViewPort(viewport)
            if (rate != null) setFrameRateRange(Range(rate.min, rate.max))
        }.build()
}

// Run probes serially on IO. An OEM exception in one profile must not hide other lenses.
internal class CameraCatalog {
    private var incomplete = false

    private inline fun <T> probe(read: () -> T): T? = try {
        read()
    } catch (failure: Exception) {
        if (failure is kotlinx.coroutines.CancellationException) throw failure
        incomplete = true
        null
    }

    suspend fun inspect(infos: List<CameraInfo>, microphone: Boolean): Catalog {
        val all = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { it.isEncoder }
        val encoders = VideoCodec.entries.flatMap { type ->
            all.filter { type.mime in it.supportedTypes }.map { Encoder(type, it.name, it.isHardwareAccelerated) }
        }
        // CameraX 1.7 Recorder also opens its surface encoder by MIME. A different installed
        // hardware codec is not proof that the platform default can record this configuration.
        val defaults = encoders.map { it.codec }.distinct().mapNotNull { codec ->
            probe {
                val instance = MediaCodec.createEncoderByType(codec.mime)
                try { codec to instance.codecInfo } finally { instance.release() }
            }
        }
        val lenses = infos.filter {
            it.lensFacing == CameraSelector.LENS_FACING_BACK || it.lensFacing == CameraSelector.LENS_FACING_FRONT
        }.mapNotNull { info -> probe { inspectLens(info, defaults) } }.sortedBy { it.front }
        val audio = microphone && all.any { MediaFormat.MIMETYPE_AUDIO_AAC in it.supportedTypes }
        val detected = encoders.map { installed ->
            installed.copy(preferred = defaults.any { (type, info) ->
                type == installed.codec && info.name == installed.name
            })
        }
        return Catalog(lenses, detected, audio, incomplete)
    }

    private suspend fun inspectLens(
        camera: CameraInfo,
        encoders: List<Pair<VideoCodec, MediaCodecInfo>>,
    ): Lens {
        val metadata = camera.cameraCharacteristics
        val map = checkNotNull(metadata[CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP])
        val sizes = map.getOutputSizes(ImageFormat.PRIVATE).orEmpty().sortedByDescending { it.width }
        val ae = camera.supportedFrameRateRanges.map { FrameRate(it.lower, it.upper) }
        val modes = mutableListOf<VideoMode>()
        for ((codec, encoder) in encoders) {
            val caps = probe { encoder.getCapabilitiesForType(codec.mime) } ?: continue
            if (COLOR_FormatSurface !in caps.colorFormats) continue
            val qualities = probe {
                Recorder.getVideoCapabilities(camera, codec.mime)?.getSupportedQualities(DynamicRange.SDR)
            } ?: continue
            for ((quality, size) in tiers) {
                currentCoroutineContext().ensureActive()
                if (quality !in qualities || size !in sizes) continue
                // CameraX selects the first encoder-compatible SD size for this camera.
                if (quality == Quality.SD && size != tiers.firstOrNull { (tier, candidate) ->
                        tier == Quality.SD && candidate in sizes &&
                            caps.videoCapabilities?.isSizeSupported(candidate.width, candidate.height) == true
                    }?.second) continue
                val duration = probe { map.getOutputMinFrameDuration(ImageFormat.PRIVATE, size) } ?: continue
                val base = probe { Streams(quality, codec, VideoPolicy.targetBitrate(size.height, 30)) } ?: continue
                val ranges = probe {
                    camera.getSupportedFrameRateRanges(base.session()).map { FrameRate(it.lower, it.upper) }.toSet()
                } ?: continue
                // Only discard the variable alternative after a fixed session validates.
                for (rate in ranges.sortedWith(compareBy<FrameRate> { it.max }.thenByDescending { it.min })) {
                    currentCoroutineContext().ensureActive()
                    if (modes.any { it.width == size.width && it.codec == codec && it.rate.max == rate.max }) continue
                    probe {
                        val video = checkNotNull(caps.videoCapabilities)
                        val bitrate = video.bitrateRange.clamp(VideoPolicy.targetBitrate(size.height, rate.max))
                        val format = MediaFormat.createVideoFormat(codec.mime, size.width, size.height).apply {
                            setInteger(MediaFormat.KEY_COLOR_FORMAT, COLOR_FormatSurface)
                            setInteger(MediaFormat.KEY_FRAME_RATE, rate.max)
                            setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                        }
                        val points = video.supportedPerformancePoints.orEmpty()
                        val point = PerformancePoint(size.width, size.height, rate.max)
                        val confirmed = points.any { it.covers(point) }
                        val mode = VideoMode(camera.cameraId, size.width, size.height, rate, codec,
                            encoder.name, encoder.isHardwareAccelerated, bitrate, confirmed)
                        val formatOk = video.areSizeAndRateSupported(size.width, size.height, rate.max.toDouble()) &&
                            caps.isFormatSupported(format)
                        val streams = if (rate.max == 30 && bitrate == VideoPolicy.targetBitrate(size.height, 30))
                            base else Streams(mode)
                        val session = streams.session(rate)
                        val exact = streams === base || Range(rate.min, rate.max) in
                            camera.getSupportedFrameRateRanges(session)
                        if (VideoPolicy.eligible(mode, ranges, duration, formatOk,
                                exact && camera.isSessionConfigSupported(session),
                                points.isNotEmpty() && !confirmed)) {
                            modes.add(mode)
                        }
                    }
                }
            }
        }
        val focus = (metadata[CameraCharacteristics.CONTROL_MAX_REGIONS_AF] ?: 0) > 0 &&
            (metadata[CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE] ?: 0f) > 0f
        return Lens(camera.cameraId, camera.lensFacing == CameraSelector.LENS_FACING_FRONT, sizes, ae, modes, focus)
    }
}
