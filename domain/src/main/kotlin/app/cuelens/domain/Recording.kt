package app.cuelens.domain

enum class VideoCodec(val mime: String, val label: String) {
    AVC("video/avc", "H.264"), HEVC("video/hevc", "H.265"),
}

data class FrameRate(val min: Int, val max: Int) {
    override fun toString() = if (min == max) "$max" else "$min–$max"
}

data class VideoMode(
    val cameraId: String,
    val width: Int,
    val height: Int,
    val rate: FrameRate,
    val codec: VideoCodec,
    val encoder: String,
    val hardware: Boolean,
    val bitrate: Int,
    val performanceConfirmed: Boolean,
) {
    // Include a 2% budget for MP4 sample tables, metadata and rate variation.
    // Once the encoder has settled, use observed throughput if it is higher.
    fun bytesPerMinute(audio: Boolean, observed: Long = 0): Long {
        val target = (bitrate.toLong() + if (audio) AUDIO_BITRATE else 0) * 60 / 8
        val payload = maxOf(target, observed)
        return payload + payload / 50
    }

    // Keep room for filesystem updates, muxer finalization and a short burst above target.
    fun reserve(audio: Boolean, observed: Long = 0) =
        maxOf(64L * 1024 * 1024, bytesPerMinute(audio, observed) / 6)

    // Short takes and the first keyframe are too noisy to use for automatic selection.
    fun missedTarget(frames: Long, durationUs: Long): Boolean =
        frames > 0 && durationUs >= 2_000_000 && frames * 1_000_000.0 / durationUs < rate.min * 0.90

    fun space(free: Long, audio: Boolean, observed: Long = 0): SpaceLevel = when {
        free <= reserve(audio, observed) -> SpaceLevel.Stop
        free <= reserve(audio, observed) + bytesPerMinute(audio, observed) -> SpaceLevel.Warn
        else -> SpaceLevel.Ok
    }

    companion object {
        const val AUDIO_BITRATE = 128_000
    }
}

enum class SpaceLevel { Ok, Warn, Stop }

object VideoPolicy {
    fun targetBitrate(height: Int, fps: Int): Int {
        val at30 = when (height) {
            2160 -> 60_000_000
            1440 -> 32_000_000
            1080 -> 16_000_000
            720 -> 5_000_000
            else -> 3_000_000
        }
        return when {
            height == 2160 && fps == 24 -> 50_000_000
            height == 2160 && fps == 60 -> 100_000_000
            height == 1080 && fps == 60 -> 30_000_000
            else -> (at30.toLong() * fps / 30).coerceAtMost(200_000_000).toInt()
        }
    }

    // Inputs belong to the SAME lens, size, codec, bitrate and preview + video session.
    fun eligible(
        mode: VideoMode,
        sessionRates: Set<FrameRate>,
        minimumFrameNs: Long,
        formatSupported: Boolean,
        sessionSupported: Boolean,
        performanceRejected: Boolean,
    ): Boolean {
        val rate = mode.rate
        if (rate !in sessionRates || rate.min !in 1..rate.max || rate.max !in 1..120) return false
        if (mode.bitrate <= 0 || !formatSupported || !sessionSupported || performanceRejected) return false
        if (minimumFrameNs > 0 && minimumFrameNs * rate.max > 1_005_000_000L) return false
        return mode.hardware || (mode.codec == VideoCodec.AVC && mode.height <= 720 && rate.max <= 30)
    }

    // Unknown performance points are not evidence for sustained high frame rates.
    fun automatic(modes: List<VideoMode>): List<VideoMode> = modes
        .filter { it.performanceConfirmed || it.rate.max <= 30 }
        .sortedWith(
            compareByDescending<VideoMode> { it.hardware }
                .thenByDescending { it.performanceConfirmed }
                .thenByDescending { it.height }
                .thenBy { kotlin.math.abs(it.rate.max - 30) }
                .thenByDescending { it.rate.min }
                .thenBy { it.codec },
        )
}

enum class Stage { Idle, Countdown, Starting, Recording, Paused, Finalizing }

// A new take is possible only after the output transaction for the last one has finished.
class Take {
    var stage = Stage.Idle
        private set

    fun countdown() = move(Stage.Idle, Stage.Countdown)
    fun start() = move(Stage.Countdown, Stage.Starting)
    fun started() = move(Stage.Starting, Stage.Recording)
    fun paused() = move(Stage.Recording, Stage.Paused)
    fun resumed() = move(Stage.Paused, Stage.Recording)
    fun stop(): Boolean = when (stage) {
        Stage.Countdown -> move(Stage.Countdown, Stage.Idle)
        Stage.Starting, Stage.Recording, Stage.Paused -> move(stage, Stage.Finalizing)
        else -> false
    }

    fun finish() = move(Stage.Finalizing, Stage.Idle)
    fun retrySave() = move(Stage.Idle, Stage.Finalizing)

    private fun move(from: Stage, to: Stage): Boolean {
        if (stage != from) return false
        stage = to
        return true
    }
}
