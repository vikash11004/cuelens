package app.cuelens.engine.camera

import android.content.Context
import android.net.Uri
import android.os.StatFs
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.Clock
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import com.google.common.collect.ImmutableList
import androidx.media3.effect.Crop
import androidx.media3.effect.Presentation
import androidx.media3.transformer.*
import app.cuelens.domain.ExportPlan
import kotlinx.coroutines.*
import java.io.File
import java.io.IOException

internal class RenderFailure(cause: Exception) : IOException(cause)

// A process-specific prefix prevents startup recovery from touching a live render.
internal object RenderCache {
    private val prefix = "render-${java.util.UUID.randomUUID()}-"
    fun create(directory: File): File = File.createTempFile(prefix, ".mp4", directory)

    fun recover(cache: File) {
        val dir = File(cache, "renders")
        if (!dir.exists()) return
        val files = dir.listFiles() ?: throw IOException("Cannot inspect render cache")
        for (file in files) {
            if (file.isFile && file.name.startsWith("render-") && file.name.endsWith(".mp4") &&
                !file.name.startsWith(prefix) && !file.delete() && file.exists()) {
                throw IOException("Cannot remove interrupted render")
            }
        }
    }
}

// Only transformed copies pass through the decoder. Never render the viewfinder or UI.
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal class VideoExport(private val context: Context) {
    private val resolver = context.contentResolver

    suspend fun save(movie: Movie, plan: ExportPlan?, progress: (Int) -> Unit): Uri {
        val gallery = GalleryExport(resolver)
        if (plan == null || plan.copyOnly) return gallery.copy(movie, progress)
        require(movie.frame?.display == plan.source)
        return withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "renders")
            check(dir.isDirectory || dir.mkdirs())
            if (StatFs(dir.path).availableBytes < movie.bytes + 64L * 1024 * 1024) throw InsufficientSpace()
            val temp = RenderCache.create(dir)
            try {
                val result = try {
                    try {
                        render(movie, plan, temp, progress, false)
                    } catch (failure: ExportException) {
                        if (failure.errorCode !in setOf(ExportException.ERROR_CODE_DECODING_FAILED,
                                ExportException.ERROR_CODE_DECODER_INIT_FAILED, ExportException.ERROR_CODE_ENCODING_FAILED,
                                ExportException.ERROR_CODE_ENCODER_INIT_FAILED)) throw failure
                        ensureActive()
                        android.util.Log.w("vena", "Codec failed during export. Retrying with software codecs.")
                        check(!temp.exists() || temp.delete())
                        progress(0)
                        render(movie, plan, temp, progress, true)
                    }
                    ensureActive()
                    val output = PendingMovie(resolver, Uri.fromFile(temp)) {}.published()
                    check(output.frame?.display == plan.output && output.audio == movie.audio &&
                        output.durationUs > 0 && output.mime == MimeTypes.VIDEO_H264)
                    output
                } catch (failure: Exception) {
                    if (failure is CancellationException) throw failure
                    throw RenderFailure(failure)
                }
                gallery.copy(result) { progress(90 + it / 10) }
            } finally {
                if (!temp.delete() && temp.exists()) android.util.Log.w("vena", "Render cache cleanup failed")
            }
        }
    }

    private suspend fun render(movie: Movie, plan: ExportPlan, file: File, progress: (Int) -> Unit, software: Boolean) =
        withContext(Dispatchers.Main.immediate) {
            val effects = buildList<Effect> {
                if (plan.zoom != 100) {
                    val half = 100f / plan.zoom
                    add(Crop(-half, half, -half, half))
                }
                add(Presentation.createForWidthAndHeight(plan.output.width, plan.output.height,
                    Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP))
            }
            val item = EditedMediaItem.Builder(MediaItem.fromUri(movie.uri))
                .setEffects(Effects(emptyList(), effects)).build()
            val done = CompletableDeferred<Unit>()
            val transformer = Transformer.Builder(context).setVideoMimeType(MimeTypes.VIDEO_H264)
                .apply {
                    if (software) {
                        val decoder = DefaultDecoderFactory.Builder(context)
                            .setMediaCodecSelector { mime, secure, tunneled ->
                                MediaCodecSelector.DEFAULT.getDecoderInfos(mime, secure, tunneled)
                                    .filter { it.softwareOnly }
                            }.build()
                        setAssetLoaderFactory(ExoPlayerAssetLoader.Factory(context, decoder, Clock.DEFAULT))
                        setEncoderFactory(DefaultEncoderFactory.Builder(context)
                            .setVideoEncoderSelector { mime ->
                                ImmutableList.copyOf(EncoderSelector.DEFAULT.selectEncoderInfos(mime)
                                    .filter { it.isSoftwareOnly })
                            }.build())
                    }
                }
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, result: ExportResult) {
                        done.complete(Unit)
                    }

                    override fun onError(composition: Composition, result: ExportResult, exception: ExportException) {
                        done.completeExceptionally(exception)
                    }
                }).build()
            try {
                transformer.start(item, file.absolutePath)
                val position = ProgressHolder()
                while (!done.isCompleted) {
                    delay(200)
                    if (transformer.getProgress(position) == Transformer.PROGRESS_STATE_AVAILABLE) {
                        progress(position.progress.coerceIn(0, 100) * 9 / 10)
                    }
                }
                done.await()
            } finally {
                if (!done.isCompleted) transformer.cancel()
            }
        }
}
