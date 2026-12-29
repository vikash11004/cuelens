package app.cuelens

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import app.cuelens.data.*
import app.cuelens.domain.Appearance
import app.cuelens.domain.ThemePreference
import app.cuelens.engine.DeviceFiles
import app.cuelens.engine.InvalidDocument
import app.cuelens.engine.LowSpace
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.UUID

class RecoveryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun boundedStagingCleansUpAfterFailuresAndRetry() {
        val staging = File(context.noBackupFilesDir, "staging")
        val data = ByteArray(8193) { 1 }
        var bytes = 0L
        val files = DeviceFiles(context) { bytes }
        fun copy(limit: Long) = runBlocking(Dispatchers.IO) {
            files.stageStream(limit, null) { data.inputStream() }
        }
        assertThrows(LowSpace::class.java) { copy(9000) }
        bytes = 8L * 1024 * 1024
        assertThrows(InvalidDocument::class.java) { copy(8192) }
        assertTrue(staging.listFiles()!!.none { it.extension == "part" })
        copy(8193)
        assertTrue(staging.listFiles()!!.none { it.extension == "part" })
    }

    @Test fun migrateV1AndReadEncryptedText() = runBlocking {
        val name = UUID.randomUUID().toString()
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
            db.execSQL("CREATE TABLE scripts(id TEXT PRIMARY KEY NOT NULL,title TEXT NOT NULL,content TEXT NOT NULL,modifiedAtMillis INTEGER NOT NULL)")
            db.execSQL("INSERT INTO scripts VALUES ('test','sample title','sample content',123)")
            db.version = 1
        }
        val db = Room.databaseBuilder(context, CueDatabase::class.java, name)
            .addMigrations(protectScriptFields, app.cuelens.data.libraryMigration).build()
        try {
            val row = ScriptRow("test", "sample title", "sample content", 123)
            assertEquals(row, db.scripts().find(row.id))
            db.openHelper.readableDatabase.query("SELECT title,content FROM scripts").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertFalse(cursor.getBlob(0).decodeToString().contains(row.title))
                assertFalse(cursor.getBlob(1).decodeToString().contains(row.content))
            }
            val updated = row.copy(content = "新しい原稿 🎬")
            db.scripts().save(updated)
            assertEquals(updated, db.scripts().find(row.id))
        } finally {
            db.close()
            assertTrue(context.deleteDatabase(name))
        }
    }

    @Test fun corruptThemeRecoversAndNextWriteClearsNotice() = runBlocking {
        val file = File(context.cacheDir, "${UUID.randomUUID()}.preferences_pb")
        file.writeBytes(byteArrayOf(0x0a, 0x32, 0x01))
        val job = SupervisorJob()
        try {
            val store = PreferenceDataStoreFactory.create(
                corruptionHandler = repairSettings, scope = CoroutineScope(job + Dispatchers.IO),
            ) { file }
            val preferences = DevicePreferences(store)
            assertEquals(ThemePreference(Appearance.System, true), preferences.theme.first())
            preferences.setAppearance(Appearance.Dark)
            assertEquals(ThemePreference(Appearance.Dark), preferences.theme.first())
        } finally {
            job.cancelAndJoin()
            assertTrue(file.delete())
        }
    }

    @Test fun interruptedStagingCleanupKeepsCompletedCopies() = runBlocking {
        val directory = File(context.noBackupFilesDir, "staging")
        assertTrue(directory.isDirectory || directory.mkdir())
        val partial = File.createTempFile("incoming", ".part", directory)
        val completed = File.createTempFile("finished", ".copy", directory)
        try {
            DeviceFiles(context).recoverStaging()
            assertFalse(partial.exists())
            assertTrue(completed.isFile)
        } finally {
            assertTrue(completed.delete())
        }
    }
}
