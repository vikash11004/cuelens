package app.cuelens.engine.camera

import android.content.ClipData
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.ParcelFileDescriptor.AutoCloseInputStream
import android.os.ParcelFileDescriptor.AutoCloseOutputStream
import android.provider.MediaStore
import android.provider.MediaStore.Video.Media
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

internal class InsufficientSpace : IOException()

// Originals are published in place. Only an explicit additional copy uses this path.
// The separate folder keeps partial copies out of interrupted recording recovery.
internal class GalleryExport(private val resolver: ContentResolver) {
    suspend fun copy(source: Movie, progress: (Int) -> Unit): Uri = withContext(Dispatchers.IO) {
        val input = checkNotNull(resolver.openFileDescriptor(source.uri, "r"))
        AutoCloseInputStream(input).use { stream ->
            val length = input.statSize
            check(length > 0 && length == source.bytes)
            if (MovieStore(resolver).capacity() - length < 64L * 1024 * 1024) throw InsufficientSpace()
            val values = ContentValues().apply {
                put(Media.DISPLAY_NAME, "CueLens_${UUID.randomUUID()}.mp4")
                put(Media.MIME_TYPE, "video/mp4")
                put(Media.RELATIVE_PATH, "Movies/CueLens/Exports")
                put(Media.IS_PENDING, 1)
            }
            val videos = Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val target = resolver.insert(videos, values) ?: throw IOException("MediaStore insert")
            try {
                val output = checkNotNull(resolver.openFileDescriptor(target, "w"))
                AutoCloseOutputStream(output).use { out ->
                    val buffer = ByteArray(256 * 1024)
                    var copied = 0L
                    var previous = -1
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = stream.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        copied += n
                        val percent = (copied * 100 / length).toInt().coerceAtMost(99)
                        if (percent != previous) {
                            progress(percent)
                            previous = percent
                        }
                    }
                    out.fd.sync()
                    check(copied == length && output.statSize == length)
                }
                currentCoroutineContext().ensureActive()
                val ready = ContentValues().apply { put(Media.IS_PENDING, 0) }
                check(resolver.update(target, ready, null, null) == 1)
                progress(100)
                target
            } catch (failure: Exception) {
                // Never delete a published file, even if the provider failed after committing.
                resolver.delete(target, "${Media.IS_PENDING}=1", null)
                throw failure
            }
        }
    }
}

internal fun movieIntent(uri: Uri, share: Boolean): Intent {
    require(uri.scheme == ContentResolver.SCHEME_CONTENT && uri.authority == MediaStore.AUTHORITY)
    val intent = if (share) Intent(Intent.ACTION_SEND).apply {
        type = "video/mp4"
        putExtra(Intent.EXTRA_STREAM, uri)
    } else Intent(Intent.ACTION_VIEW).setDataAndType(uri, "video/mp4")
    return intent.apply {
        clipData = ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
