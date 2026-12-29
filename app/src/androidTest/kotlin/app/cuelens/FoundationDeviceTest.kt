package app.cuelens

import android.content.pm.PackageManager
import android.net.Uri
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import app.cuelens.data.CueDatabase
import app.cuelens.data.ScriptRow
import app.cuelens.engine.DeviceFiles
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class FoundationDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun roomUpsertPreservesSingleIdentity() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, CueDatabase::class.java).build()
        try {
            val dao = db.scripts()
            assertEquals(0, dao.observeCount().first())
            val row = ScriptRow("unit", "Test", "text", 1)
            dao.save(row)
            dao.save(row.copy(modifiedAtMillis = 2))
            assertEquals(1, dao.observeCount().first())
        } finally {
            db.close()
        }
    }

    @Test fun privateStorageRejectsRawFilePaths() {
        val files = DeviceFiles(context)
        assertTrue(runBlocking { files.availableBytes() } >= 0)
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { files.copyDocument(Uri.parse("file:///private"), 100) }
        }
    }

    @Suppress("DEPRECATION")
    @Test fun captureAndLocalNetworkWithoutBroadStorage() {
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        assertTrue("android.permission.CAMERA" in info.requestedPermissions.orEmpty())
        assertTrue("android.permission.RECORD_AUDIO" in info.requestedPermissions.orEmpty())
        assertTrue("android.permission.INTERNET" in info.requestedPermissions.orEmpty())
        assertTrue("android.permission.ACCESS_LOCAL_NETWORK" in info.requestedPermissions.orEmpty())
        val forbidden = setOf("READ_EXTERNAL_STORAGE",
            "WRITE_EXTERNAL_STORAGE", "READ_MEDIA_VIDEO", "MANAGE_EXTERNAL_STORAGE")
        assertTrue(info.requestedPermissions.orEmpty().none { it.substringAfterLast('.') in forbidden })
    }
}
