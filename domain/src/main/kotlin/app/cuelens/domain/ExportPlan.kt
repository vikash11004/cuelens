package app.cuelens.domain

enum class CanvasRatio(val size: FrameSize?) {
    Original(null), Vertical(FrameSize(9, 16)), Wide(FrameSize(16, 9)), Square(FrameSize(1, 1)), Feed(FrameSize(4, 5))
}

/** All geometry is relative to the upright image, including files with an MP4 rotation matrix. */
data class ExportPlan(val source: FrameSize, val ratio: CanvasRatio, val zoom: Int = 100, val limit: Int? = null) {
    init {
        require(zoom in 100..300)
        require(limit == null || limit in setOf(720, 1080, 2160))
    }
    private val units = ratio.size ?: source
    private val base = source.centerCrop(units)
    private val scale = minOf(1f, (limit ?: Int.MAX_VALUE) / minOf(base.width, base.height))
    val output: FrameSize = when {
        scale == 1f && source.ratio == units.ratio -> source
        ratio.size == null -> FrameSize(even(base.width * scale), even(base.height * scale))
        else -> {
            val count = even(minOf(base.width / units.width, base.height / units.height) * scale)
            FrameSize(units.width * count, units.height * count)
        }
    }
    val copyOnly = zoom == 100 && source == output
    val visible = source.centerCrop(output).let {
        val w = it.width * 100 / zoom
        val h = it.height * 100 / zoom
        Crop((source.width - w) / 2, (source.height - h) / 2, w, h)
    }

    private fun even(value: Float) = ((value + .0001f).toInt() / 2 * 2).coerceAtLeast(2)
}

fun movieFilename(input: String): String? {
    val stem = input.trim().replace(Regex("(?i)\\.mp4$"), "").trim()
    if (stem.isEmpty() || stem.startsWith('.') || stem.endsWith('.') || stem.toByteArray().size > 180 ||
        stem.any { it.isISOControl() || it in "\\/:*?\"<>|" || it in '\u202a'..'\u202e' || it in '\u2066'..'\u2069' }) return null
    return "$stem.mp4"
}
