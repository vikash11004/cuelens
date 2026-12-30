package app.cuelens.connectivity

import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import app.cuelens.data.Chapter
import app.cuelens.domain.Overlay
import app.cuelens.domain.PromptStyle
import java.io.StringWriter

// Ordered JSON array inside a UTF-8 field. No paths, device preferences, folder names or executable actions.
internal class Snapshot(val title: String, val body: String, val chapters: List<Chapter>, val style: PromptStyle) {
    fun encode(): String {
        val buffer = StringWriter()
        JsonWriter(buffer).use { out ->
            out.beginArray().value(title).value(body)
            writeStyle(out, style)
            out.beginArray()
            for (chapter in chapters) out.value(chapter.offset.toLong()).value(chapter.name)
            out.endArray().endArray()
        }
        return buffer.toString()
    }

    companion object {
        private fun writeStyle(out: JsonWriter, style: PromptStyle) {
            with(style) {
                listOf(wpm, size, font, ink, paper, opacity, spacing, width, margin, guide, seconds)
                    .forEach { out.value(it.toLong()) }
                out.value(highlight).value(showGuide).value(horizontal).value(vertical)
                with(overlay) { listOf(x, y, this.width, height).forEach { out.value(it.toDouble()) } }
            }
        }

        private fun number(input: JsonReader, range: IntRange): Int {
            require(input.peek() == JsonToken.NUMBER)
            return input.nextInt().also { require(it in range) }
        }

        private fun readStyle(input: JsonReader): PromptStyle {
            fun fraction(): Float {
                require(input.peek() == JsonToken.NUMBER)
                return input.nextDouble().toFloat().also { require(it in 0f..1f) }
            }
            return PromptStyle(
                wpm = number(input, 30..360), size = number(input, 16..80), font = number(input, 0..2),
                ink = number(input, 0..3), paper = number(input, 0..3), opacity = number(input, 0..100),
                spacing = number(input, 100..200), width = number(input, 35..100), margin = number(input, 0..64),
                guide = number(input, 10..90), seconds = number(input, 0..10).also { require(it in listOf(0, 3, 5, 10)) },
                highlight = input.nextBoolean(), showGuide = input.nextBoolean(),
                horizontal = input.nextBoolean(), vertical = input.nextBoolean(),
                overlay = Overlay(fraction(), fraction(), fraction(), fraction())
            )
        }

        fun encodeStyle(style: PromptStyle): String {
            val buffer = StringWriter()
            JsonWriter(buffer).use {
                it.beginArray()
                writeStyle(it, style)
                it.endArray()
            }
            return buffer.toString()
        }

        fun decodeStyle(text: String): PromptStyle = JsonReader(text.reader()).use {
            it.beginArray()
            val result = readStyle(it)
            it.endArray()
            require(it.peek() == JsonToken.END_DOCUMENT)
            result
        }

        fun decode(text: String): Snapshot = JsonReader(text.reader()).use { input ->
            fun string(limit: Int): String {
                require(input.peek() == JsonToken.STRING)
                return input.nextString().also {
                    require(it.length <= limit && '\u0000' !in it)
                    require(it.encodeToByteArray(throwOnInvalidSequence = true).size <= limit * 4)
                }
            }
            input.beginArray()
            val title = string(160)
            val body = string(100_000)
            require(body.isNotBlank())
            val style = readStyle(input)
            val chapters = mutableListOf<Chapter>()
            input.beginArray()
            while (input.hasNext()) {
                require(chapters.size < 250)
                chapters += Chapter(number(input, (chapters.lastOrNull()?.offset ?: 0)..body.length), string(100))
            }
            input.endArray()
            input.endArray()
            require(input.peek() == JsonToken.END_DOCUMENT)
            Snapshot(title, body, chapters, style)
        }
    }
}
