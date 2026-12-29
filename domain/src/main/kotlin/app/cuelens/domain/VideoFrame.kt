package app.cuelens.domain

import kotlin.math.abs

data class FrameSize(val width: Int, val height: Int) {
    init { require(width > 0 && height > 0) }

    val aspect get() = width.toFloat() / height
    val ratio: String get() {
        var a = width
        var b = height
        while (b != 0) {
            val rem = a % b
            a = b
            b = rem
        }
        return "${width / a}:${height / a}"
    }

    fun rotated(degrees: Int): FrameSize {
        require(degrees in 0..270 && degrees % 90 == 0)
        return if (degrees % 180 == 0) this else FrameSize(height, width)
    }

    // Source pixels visible when scaling uniformly to fill a centered target.
    fun centerCrop(target: FrameSize): Crop {
        val w = minOf(width.toFloat(), height * target.aspect)
        val h = minOf(height.toFloat(), width / target.aspect)
        return Crop((width - w) / 2, (height - h) / 2, w, h)
    }

    override fun toString() = "$width × $height"
}

data class Crop(val left: Float, val top: Float, val width: Float, val height: Float) {
    fun trimsEdges() = abs(left) > 1f || abs(top) > 1f
}

// CameraInfo supplies sensor-relative degrees for the selected facing and natural orientation.
// The preview follows the display. Only the recorder target is frozen at the shutter.
data class Framing(val buffer: FrameSize, val rotation: Int) {
    val display = buffer.rotated(rotation)

    fun matches(actual: Framing): Boolean {
        if (actual.display != display) return false
        // CameraX can rotate pixels before encoding. When dimensions stay the same,
        // also detect a reversed MP4 matrix.
        return actual.buffer != buffer || actual.rotation == rotation
    }
}

fun recordingTarget(display: Int, physical: Int?, locked: Int?): Int =
    (locked ?: physical ?: display).also { require(it in 0..3) }
