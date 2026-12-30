package app.cuelens.engine

import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.provider.DocumentsContract
import app.cuelens.domain.StorageSpace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID

// Only picker-granted document URIs enter this boundary. Never turn provider names into paths.
class LowSpace : IOException()
class InvalidDocument : IOException()

interface DeviceStorage : StorageSpace {
    suspend fun recoverStaging()
    suspend fun checkDocument(uri: Uri)
}

class DeviceFiles(
    private val context: Context,
    private val capacity: () -> Long = { StatFs(context.filesDir.absolutePath).availableBytes },
) : DeviceStorage {
    private val staging by lazy { File(context.noBackupFilesDir, "staging") }
    private val lock = Mutex()

    override suspend fun availableBytes(): Long = withContext(Dispatchers.IO) {
        capacity()
    }

    // The production graph owns one instance. Cleanup and writers share the same lock.
    override suspend fun recoverStaging() = withContext(Dispatchers.IO) {
        lock.withLock {
            app.cuelens.engine.camera.RenderCache.recover(context.cacheDir)
            if (staging.exists()) {
                val pending = staging.listFiles() ?: throw IOException("Cannot inspect staging")
                pending.filter { it.isFile && it.name.endsWith(".part") }.forEach(::remove)
            }
            // Previous builds placed temporary files directly under noBackupFilesDir.
            val legacy = context.noBackupFilesDir.listFiles() ?: throw IOException("Cannot inspect temporary files")
            legacy.filter { it.isFile && it.name.matches(Regex("incoming[0-9-]+[.]part")) }.forEach(::remove)
        }
    }

    suspend fun copyDocument(uri: Uri, maxBytes: Long): UUID = withContext(Dispatchers.IO) {
        lock.withLock {
            val id = UUID.randomUUID()
            stage(uri, maxBytes, file(id))
            id
        }
    }

    override suspend fun checkDocument(uri: Uri) = withContext(Dispatchers.IO) {
        lock.withLock {
            require(uri.scheme == "content" && DocumentsContract.isDocumentUri(context, uri))
            if (context.contentResolver.getType(uri) != "text/plain") throw InvalidDocument()
            stage(uri, 1024L * 1024, null)
        }
    }

    private suspend fun stage(uri: Uri, maxBytes: Long, output: File?) {
        require(maxBytes > 0)
        require(uri.scheme == "content" && DocumentsContract.isDocumentUri(context, uri))
        stageStream(maxBytes, output) { context.contentResolver.openInputStream(uri) ?: throw IOException() }
    }

    internal suspend fun stageStream(maxBytes: Long, output: File?, open: () -> InputStream) {
        if (!staging.isDirectory && !staging.mkdir()) throw IOException("Cannot create staging")
        val temp = File.createTempFile("incoming", ".part", staging)
        try {
            open().use { input ->
                temp.outputStream().use { sink ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var remaining = maxBytes
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val size = input.read(buffer)
                        if (size == -1) break
                        if (size == 0 || size > remaining) throw InvalidDocument()
                        // Leave headroom for filesystem metadata and app state.
                        if (capacity() < size + 1024L * 1024) throw LowSpace()
                        sink.write(buffer, 0, size)
                        remaining -= size
                    }
                    sink.fd.sync()
                }
            }
            currentCoroutineContext().ensureActive()
            if (output == null) remove(temp)
            else if (!temp.renameTo(output)) throw IOException("Cannot finalize private copy")
        } catch (error: Throwable) {
            if (temp.exists() && !temp.delete()) error.addSuppressed(IOException("Cleanup failed"))
            throw error
        }
    }

    private fun remove(file: File) {
        if (!file.delete()) throw IOException("Cannot remove staging file")
    }

    suspend fun deleteCopy(id: UUID) = withContext(Dispatchers.IO) {
        if (!file(id).delete()) throw IOException("Cannot delete private copy")
    }

    private fun file(id: UUID) = File(context.noBackupFilesDir, "$id.copy")
}
