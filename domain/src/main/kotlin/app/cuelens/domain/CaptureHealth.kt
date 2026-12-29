package app.cuelens.domain

// No audio samples, device identifiers or filenames leave the camera adapter.
class CaptureHealth {
    var bytesPerMinute = 0L
        private set
    var quiet = false
        private set
    private var lastSignalNs = 0L

    fun update(durationNs: Long, bytes: Long, amplitude: Double?) {
        if (durationNs >= 3_000_000_000L && bytes > 0) {
            bytesPerMinute = (bytes.toDouble() * 60_000_000_000.0 / durationNs).toLong()
        }
        if (amplitude == null) return
        if (amplitude > 0) lastSignalNs = durationNs
        quiet = durationNs - lastSignalNs >= 3_000_000_000L
    }
}

data class TrackTiming(val startUs: Long, val durationUs: Long) {
    // Boundary discrepancies flag a timing risk. Only a real sync marker can test lip sync.
    fun differsFrom(other: TrackTiming): Boolean {
        if (startUs < 0 || other.startUs < 0) return false
        if (kotlin.math.abs(startUs - other.startUs) > 50_000L) return true
        if (durationUs <= 0 || other.durationUs <= 0) return false
        return kotlin.math.abs((startUs + durationUs) - (other.startUs + other.durationUs)) > 50_000L
    }
}

data class VideoSample(val frames: Long, val durationUs: Long) {
    val fps: Double? get() = if (frames > 0 && durationUs > 0) frames * 1_000_000.0 / durationUs else null
    fun reliable() = frames > 0 && durationUs >= 2_000_000
}

// Ignore the unstable region within 10° of a diagonal. Sensor angles run opposite to Surface rotation.
fun cameraRotation(orientation: Int, previous: Int?): Int? {
    if (orientation !in 0..359 || orientation % 90 in 36..54) return previous
    return (4 - (orientation + 45) / 90) % 4
}

fun fitsPreview(x: Float, y: Float, width: Int, height: Int, aspect: Float): Boolean {
    if (aspect <= 0 || width <= 0 || height <= 0) return false
    val frameWidth = minOf(width.toFloat(), height * aspect)
    val frameHeight = frameWidth / aspect
    return kotlin.math.abs(x - width / 2f) <= frameWidth / 2 &&
        kotlin.math.abs(y - height / 2f) <= frameHeight / 2
}
