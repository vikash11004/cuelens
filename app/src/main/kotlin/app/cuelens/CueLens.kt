package app.cuelens

import android.app.Application
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.Room
import app.cuelens.core.DeviceDiagnostics
import app.cuelens.data.CueDatabase
import app.cuelens.data.DevicePreferences
import app.cuelens.data.RoomLocalData
import app.cuelens.data.settingsStore
import app.cuelens.data.protectScriptFields
import app.cuelens.engine.DeviceFiles

class CueLens : Application() {
    private val files by lazy { DeviceFiles(this) }
    private val database by lazy {
        Room.databaseBuilder(this, CueDatabase::class.java, "cuelens.db")
            .addMigrations(protectScriptFields, app.cuelens.data.libraryMigration)
            .build()
    }

    val modelFactory = viewModelFactory {
        initializer { app.cuelens.connectivity.StudioModel(this@CueLens, app.cuelens.connectivity.Trust(this@CueLens)) }
        initializer { PromptModel({ database.scripts() }, app.cuelens.data.PromptStore(settingsStore)) }
        initializer {
            AppModel(
                DevicePreferences(settingsStore),
                RoomLocalData { database },
                files,
                DeviceDiagnostics,
            )
        }
    }
}
