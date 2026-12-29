package app.cuelens.core

import android.util.Log

enum class Failure { ReadPreferences, SavePreferences, ReadDatabase, ReadSpace }

fun interface Diagnostics {
    fun report(event: Failure)
}

// Opt in locally via adb log.tag.CueLens. Never accept arbitrary text or a Throwable.
object DeviceDiagnostics : Diagnostics {
    private const val TAG = "CueLens"
    override fun report(event: Failure) {
        if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, event.name)
    }

    fun postureUnavailable() {
        if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, "ReadPosture")
    }

    fun frameCountUnavailable() {
        if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, "ReadFrameCount")
    }
}
