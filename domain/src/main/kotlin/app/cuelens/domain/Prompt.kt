package app.cuelens.domain

import java.text.BreakIterator
import kotlin.math.ceil

// Position is measured in fractional words. Rewrapping a page never changes the timeline.
class ScriptWords(text: String) {
    val starts: IntArray
    val count get() = starts.size

    init {
        val breaks = BreakIterator.getWordInstance()
        breaks.setText(text)
        val offsets = mutableListOf<Int>()
        var start = breaks.first()
        var end = breaks.next()
        while (end != BreakIterator.DONE) {
            if ((start until end).any { Character.isLetterOrDigit(text.codePointAt(it)) }) offsets.add(start)
            start = end
            end = breaks.next()
        }
        if (offsets.isEmpty() && text.isNotBlank()) offsets.add(text.indexOfFirst { !it.isWhitespace() })
        starts = offsets.toIntArray()
    }

    fun duration(wpm: Int) = ceil(count * 60.0 / wpm.coerceAtLeast(1)).toInt()
}

// Map time to actual wrapped line centers and back. Interpolate across paragraph gaps.
// Hold the final line at the guide through the end of its speaking time.
class LineMap(words: ScriptWords, lineFor: (Int) -> Int, center: (Int) -> Float) {
    private val offsets: DoubleArray
    private val centers: FloatArray
    init {
        require(words.count > 0)
        val indices = mutableListOf<Double>()
        val positions = mutableListOf<Float>()
        var last = -1
        words.starts.forEachIndexed { index, start ->
            val line = lineFor(start)
            if (line != last) {
                indices.add(index.toDouble())
                positions.add(center(line))
                last = line
            }
        }
        offsets = indices.toDoubleArray()
        centers = positions.toFloatArray()
    }

    fun y(position: Double): Float {
        val hit = offsets.binarySearch(position)
        if (hit >= 0) return centers[hit]
        val i = -hit - 1
        if (i == 0) return centers.first()
        if (i == centers.size) return centers.last()
        val t = (position - offsets[i - 1]) / (offsets[i] - offsets[i - 1])
        return centers[i - 1] + (centers[i] - centers[i - 1]) * t.toFloat()
    }

    fun word(y: Float): Double {
        val hit = centers.binarySearch(y)
        if (hit >= 0) return offsets[hit]
        val i = -hit - 1
        if (i == 0) return 0.0
        if (i == centers.size) return offsets.last()
        val t = (y - centers[i - 1]) / (centers[i] - centers[i - 1])
        return offsets[i - 1] + (offsets[i] - offsets[i - 1]) * t
    }
}

class ReadingClock(val count: Int, initial: Double = 0.0) {
    var position = initial.coerceIn(0.0, count.toDouble())
        private set
    var running = false
        private set
    private var previous: Long? = null
    val progress get() = if (count == 0) 0f else (position / count).toFloat()

    fun play() {
        if (running || count == 0) return
        if (position >= count) position = 0.0
        previous = null
        running = true
    }

    fun pause() { running = false }
    fun seek(word: Double) {
        position = word.coerceIn(0.0, count.toDouble())
        previous = null
        if (position >= count) pause()
    }

    fun tick(nanos: Long, wpm: Int) {
        if (!running) return
        val last = previous ?: nanos
        if (nanos < last) return
        previous = nanos
        position = minOf(count.toDouble(), position + (nanos - last) * (wpm / 60_000_000_000.0))
        if (position >= count) pause()
    }

    // Only transitions control playback. Status updates must respect a manual pause.
    fun recordingChanged(from: Stage, to: Stage) {
        if (from == to) return
        if (to == Stage.Recording) play() else pause()
    }
}

// Fractions of the safe pane, including actual top-left offset.
data class Overlay(val x: Float = .05f, val y: Float = 0f, val width: Float = .9f, val height: Float = .55f) {
    fun bounded(minWidth: Float, minHeight: Float): Overlay {
        val w = width.coerceIn(minWidth.coerceIn(0f, 1f), 1f)
        val h = height.coerceIn(minHeight.coerceIn(0f, 1f), 1f)
        return Overlay(x.coerceIn(0f, 1f - w), y.coerceIn(0f, 1f - h), w, h)
    }
}

data class PromptStyle(
    val wpm: Int = 120,
    val size: Int = 30,
    val font: Int = 0,
    val ink: Int = 0,
    val paper: Int = 0,
    val opacity: Int = 75,
    val spacing: Int = 120,
    val width: Int = 100,
    val margin: Int = 12,
    val guide: Int = 35,
    val highlight: Boolean = true,
    val showGuide: Boolean = true,
    val horizontal: Boolean = false,
    val vertical: Boolean = false,
    val seconds: Int = 0,
    val brightness: Int = 0,
    val volume: Boolean = false,
    val overlay: Overlay = Overlay(),
)
