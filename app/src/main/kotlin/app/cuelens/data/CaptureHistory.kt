package app.cuelens.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import app.cuelens.domain.VideoMode
import kotlinx.coroutines.flow.first

// Scope evidence to the actual camera and encoder combination. A temporary load spike
// should not permanently disqualify a mode. A successful manual retest clears it early.
internal class CaptureHistory(private val settings: DataStore<Preferences>) {
    private fun key(mode: VideoMode) = with(mode) {
        longPreferencesKey("slow/$cameraId/$encoder/${codec.name}/$width/$height/${rate.min}/${rate.max}/$bitrate")
    }

    suspend fun slow(modes: List<VideoMode>, now: Long = System.currentTimeMillis()): Set<VideoMode> {
        val prefs = settings.data.first()
        return modes.filterTo(mutableSetOf()) { mode ->
            prefs[key(mode)]?.let { now - it in 0L until 86_400_000L } == true
        }
    }

    suspend fun record(mode: VideoMode, slow: Boolean, now: Long = System.currentTimeMillis()) {
        settings.edit {
            val key = key(mode)
            if (slow) it[key] = now else it.remove(key)
        }
    }
}
