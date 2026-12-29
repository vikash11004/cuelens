package app.cuelens.domain

import kotlinx.coroutines.flow.Flow

enum class Appearance(val key: String) {
    System("system"), Light("light"), Dark("dark");

    companion object {
        fun decode(key: String?): Appearance =
            if (key == null) System else entries.first { it.key == key }
    }
}

data class ThemePreference(val appearance: Appearance, val recovered: Boolean = false)

interface Preferences {
    val theme: Flow<ThemePreference>
    suspend fun setAppearance(value: Appearance)
}

interface LocalData {
    val scriptCount: Flow<Int>
}

fun interface StorageSpace {
    suspend fun availableBytes(): Long
}

enum class Access { Undeclared, Granted, Explain, ExplainAgain, OpenSettings }

// A denial alone does not tell us whether Android can display another prompt.
fun accessFor(
    declared: Boolean,
    granted: Boolean,
    showRationale: Boolean,
    deniedInSession: Boolean,
): Access = when {
    !declared -> Access.Undeclared
    granted -> Access.Granted
    showRationale -> Access.ExplainAgain
    deniedInSession -> Access.OpenSettings
    else -> Access.Explain
}
