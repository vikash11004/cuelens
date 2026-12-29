package app.cuelens.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import app.cuelens.domain.Overlay
import app.cuelens.domain.PromptStyle
import kotlinx.coroutines.flow.first
import org.json.JSONObject

internal class PromptStore(private val data: DataStore<Preferences>) {
    private val selected = stringPreferencesKey("reader_script")
    private fun styleKey(slot: Int) = stringPreferencesKey("reader_style_v1_$slot")
    private fun positionKey(id: String) = doublePreferencesKey("reader_word_$id")
    private fun revisionKey(id: String) = longPreferencesKey("reader_revision_$id")

    suspend fun selectedId() = data.data.first()[selected]

    suspend fun position(row: ScriptRow): Double {
        val prefs = data.data.first()
        return prefs[positionKey(row.id)]?.takeIf {
            it.isFinite() && prefs[revisionKey(row.id)] == row.modifiedAtMillis
        } ?: 0.0
    }

    suspend fun checkpoint(row: ScriptRow, word: Double) {
        data.edit {
            it[selected] = row.id
            it[positionKey(row.id)] = word
            it[revisionKey(row.id)] = row.modifiedAtMillis
        }
    }

    suspend fun forget(id: String) {
        data.edit {
            if (it[selected] == id) it.remove(selected)
            it.remove(positionKey(id))
            it.remove(revisionKey(id))
        }
    }

    suspend fun save(slot: Int, s: PromptStyle) {
        val value = JSONObject().apply {
            put("wpm", s.wpm)
            put("size", s.size)
            put("font", s.font)
            put("ink", s.ink)
            put("paper", s.paper)
            put("opacity", s.opacity)
            put("spacing", s.spacing)
            put("width", s.width)
            put("margin", s.margin)
            put("guide", s.guide)
            put("highlight", s.highlight)
            put("showGuide", s.showGuide)
            put("horizontal", s.horizontal)
            put("vertical", s.vertical)
            put("seconds", s.seconds)
            put("brightness", s.brightness)
            put("volume", s.volume)
            put("left", s.overlay.x.toDouble())
            put("top", s.overlay.y.toDouble())
            put("w", s.overlay.width.toDouble())
            put("h", s.overlay.height.toDouble())
        }
        data.edit { it[styleKey(slot)] = value.toString() }
    }

    suspend fun load(slot: Int): PromptStyle? {
        val json = JSONObject(data.data.first()[styleKey(slot)] ?: return null)
        fun number(key: String, range: IntRange) = json.getInt(key).also { require(it in range) }
        fun fraction(key: String) = json.getDouble(key).toFloat().also { require(it in 0f..1f) }
        return PromptStyle(
            wpm = number("wpm", 30..360), size = number("size", 16..80),
            font = number("font", 0..2), ink = number("ink", 0..3), paper = number("paper", 0..3),
            opacity = number("opacity", 0..100), spacing = number("spacing", 100..200),
            width = number("width", 35..100), margin = number("margin", 0..64),
            guide = number("guide", 10..90), highlight = json.getBoolean("highlight"),
            showGuide = json.getBoolean("showGuide"), horizontal = json.getBoolean("horizontal"),
            vertical = json.getBoolean("vertical"), seconds = number("seconds", 0..10),
            brightness = number("brightness", 0..100), volume = json.getBoolean("volume"),
            overlay = Overlay(fraction("left"), fraction("top"), fraction("w"), fraction("h")),
        )
    }
}
