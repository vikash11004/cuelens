package app.cuelens.engine.camera

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.provider.MediaStore.Video.Media
import app.cuelens.domain.movieFilename
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class Clip(val uri: Uri, val name: String, val added: Long, val duration: Long,
    val bytes: Long, val exported: Boolean)

// Restrict reads and edits to published app-owned MP4 rows. The URI, never a title, identifies a take.
internal class MovieCatalog(context: Context) {
    private val resolver = context.contentResolver
    private val owner = context.packageName
    private val collection = Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    private val filter = "${Media.OWNER_PACKAGE_NAME}=? AND ${Media.IS_PENDING}=0 AND " +
        "${Media.MIME_TYPE}='video/mp4' AND ${Media.RELATIVE_PATH} IN (?,?)"
    private val args = arrayOf(owner, "Movies/CueLens/", "Movies/CueLens/Exports/")

    suspend fun list() = withContext(Dispatchers.IO) { query() }

    private fun query(uri: Uri = collection): List<Clip> {
        val fields = arrayOf(Media._ID, Media.DISPLAY_NAME, Media.DATE_ADDED, Media.DURATION, Media.SIZE, Media.RELATIVE_PATH)
        return checkNotNull(resolver.query(uri, fields, filter, args, "${Media.DATE_ADDED} DESC, ${Media._ID} DESC")).use {
            buildList {
                while (it.moveToNext()) add(Clip(ContentUris.withAppendedId(collection, it.getLong(0)),
                    it.getString(1), it.getLong(2) * 1000, it.getLong(3), it.getLong(4), it.getString(5) == args[2]))
            }
        }
    }

    suspend fun find(uri: Uri) = withContext(Dispatchers.IO) {
        require(uri == ContentUris.withAppendedId(collection, ContentUris.parseId(uri)))
        query(uri).single()
    }

    suspend fun inspect(clip: Clip) = withContext(Dispatchers.IO) {
        check(find(clip.uri) == clip)
        PendingMovie(resolver, clip.uri) {}.published()
    }

    suspend fun rename(clip: Clip, title: String) = withContext(Dispatchers.IO) {
        val name = requireNotNull(movieFilename(title))
        check(find(clip.uri) == clip)
        require(query().none { it.uri != clip.uri && it.exported == clip.exported && it.name.equals(name, true) })
        val values = ContentValues().apply { put(Media.DISPLAY_NAME, name) }
        check(resolver.update(clip.uri, values, filter, args) == 1)
        find(clip.uri)
    }

    suspend fun delete(clip: Clip) = withContext(Dispatchers.IO) {
        check(find(clip.uri) == clip)
        check(resolver.delete(clip.uri, "$filter AND ${Media.DISPLAY_NAME}=?", args + clip.name) == 1)
    }
}
