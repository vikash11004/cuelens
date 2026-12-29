package app.cuelens.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.cuelens.domain.Appearance
import app.cuelens.domain.Preferences
import app.cuelens.domain.ThemePreference
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val recovered = booleanPreferencesKey("theme_recovered")
internal val repairSettings = ReplaceFileCorruptionHandler<androidx.datastore.preferences.core.Preferences> {
    // A reset also clears temporary capture history. Keep the notice until a theme is saved.
    preferencesOf(recovered to true)
}

val Context.settingsStore by preferencesDataStore(name = "settings", corruptionHandler = repairSettings)

class DevicePreferences(
    private val store: DataStore<androidx.datastore.preferences.core.Preferences>,
) : Preferences {
    private val key = stringPreferencesKey("appearance")
    override val theme = store.data.map { prefs ->
        val raw = prefs.asMap()[key]
        val mode = Appearance.entries.find { it.key == raw }
        ThemePreference(
            mode ?: Appearance.System,
            prefs.asMap()[recovered] == true || (raw != null && mode == null),
        )
    }.distinctUntilChanged()

    override suspend fun setAppearance(value: Appearance) {
        store.edit {
            it[key] = value.key
            it.remove(recovered)
        }
    }
}
