package app.cuelens

import android.os.ParcelFileDescriptor
import android.provider.MediaStore.Video.Media
import androidx.test.platform.app.InstrumentationRegistry
import app.cuelens.domain.FrameRate
import app.cuelens.domain.VideoCodec
import app.cuelens.domain.VideoMode
import app.cuelens.engine.camera.MovieStore
import app.cuelens.engine.camera.Publication
import app.cuelens.data.CaptureHistory
import app.cuelens.data.settingsStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class MovieStoreTest {
    @Test fun shareAndPlaybackGrantOnlyReadAccessToOneMovie() {
        val uri = android.content.ContentUris.withAppendedId(Media.EXTERNAL_CONTENT_URI, 42)
        for (share in listOf(true, false)) {
            val intent = app.cuelens.engine.camera.movieIntent(uri, share)
            assertEquals(if (share) android.content.Intent.ACTION_SEND else android.content.Intent.ACTION_VIEW,
                intent.action)
            assertEquals("video/mp4", intent.type)
            assertEquals(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION, intent.flags)
            assertEquals(1, intent.clipData!!.itemCount)
            assertEquals(uri, intent.clipData!!.getItemAt(0).uri)
            if (share) assertEquals(uri, androidx.core.content.IntentCompat.getParcelableExtra(
                intent, android.content.Intent.EXTRA_STREAM, android.net.Uri::class.java))
            else assertEquals(uri, intent.data)
        }
    }

    private val resolver = InstrumentationRegistry.getInstrumentation().targetContext.contentResolver
    private val store = MovieStore(resolver)
    @Test fun recoverySkipsLiveExportsAndRemovesAbandonedCopies() {
        val owner = InstrumentationRegistry.getInstrumentation().targetContext.packageName
        val copy = store.createExport(android.content.ContentValues().apply {
            put(Media.DISPLAY_NAME, "CueLens_${java.util.UUID.randomUUID()}.mp4")
            put(Media.RELATIVE_PATH, "Movies/CueLens/Exports")
            put(Media.MIME_TYPE, "video/mp4")
            put(Media.IS_PENDING, 1)
        })
        @Suppress("DEPRECATION")
        fun exists(): Boolean {
            val collection = Media.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY)
            return resolver.query(android.provider.MediaStore.setIncludePending(collection), arrayOf(Media._ID),
                "${Media._ID}=?", arrayOf(copy.uri.lastPathSegment!!), null)!!.use { it.moveToFirst() }
        }
        try {
            copy.open().use { it.fileDescriptor.sync() }
            store.recover(owner)
            assertTrue(exists())
            copy.releaseClaim()
            store.recover(owner)
            assertFalse(exists())
        } finally {
            copy.releaseClaim()
            if (exists()) resolver.delete(copy.uri, null, null)
        }
    }
    @Test fun cancellationPreservesOriginalAndRemovesPendingCopy() {
        val source = store.create()
        val data = ByteArray(512 * 1024) { it.toByte() }
        val movie = app.cuelens.engine.camera.Movie(source.uri, null, "video/avc", 0, data.size.toLong(),
            null, false, false)
        @Suppress("DEPRECATION")
        fun copies(): Set<Long> = buildSet {
            val collection = Media.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY)
            checkNotNull(resolver.query(android.provider.MediaStore.setIncludePending(collection),
                arrayOf(Media._ID), "${Media.RELATIVE_PATH}=?", arrayOf("Movies/CueLens/Exports/"), null)).use {
                while (it.moveToNext()) add(it.getLong(0))
            }
        }
        try {
            ParcelFileDescriptor.AutoCloseOutputStream(source.open()).use { it.write(data) }
            val before = copies()
            assertThrows(kotlinx.coroutines.CancellationException::class.java) {
                runBlocking {
                    app.cuelens.engine.camera.GalleryExport(resolver).copy(movie) {
                        assertTrue(it in 1..99)
                        throw kotlinx.coroutines.CancellationException("Stop copy")
                    }
                }
            }
            assertEquals(before, copies())
            assertArrayEquals(data, resolver.openInputStream(source.uri)?.use { it.readBytes() })
        } finally {
            source.abandonForTest()
            resolver.delete(source.uri, null, null)
        }
    }

    private val mode = VideoMode("test", 1280, 720, FrameRate(30, 30), VideoCodec.AVC,
        "test", true, 5_000_000, false)

    @Test fun rateHistoryIsSpecificExpiresAndClearsAfterRetest() = runBlocking {
        val settings = InstrumentationRegistry.getInstrumentation().targetContext.settingsStore
        val modes = listOf(mode, mode.copy(cameraId = "other"), mode.copy(bitrate = 4_000_000))
        try {
            CaptureHistory(settings).record(mode, true, 100)
            assertEquals(setOf(mode), CaptureHistory(settings).slow(modes, 200))
            assertTrue(CaptureHistory(settings).slow(modes, 86_400_100).isEmpty())
            CaptureHistory(settings).record(mode, false)
            assertTrue(CaptureHistory(settings).slow(modes, 200).isEmpty())
        } finally {
            CaptureHistory(settings).record(mode, false)
        }
    }

    @Test fun emptyTakeIsPendingThenRemoved() {
        val movie = store.create()
        var removed = false
        try {
            checkNotNull(resolver.query(movie.uri, arrayOf(Media.IS_PENDING, Media.MIME_TYPE,
                Media.RELATIVE_PATH), null, null, null)).use {
                assertTrue(it.moveToFirst())
                assertEquals(1, it.getInt(0))
                assertEquals("video/mp4", it.getString(1))
                assertEquals("Movies/CueLens", it.getString(2).trimEnd('/'))
            }
            removed = movie.finish(mode, false) == Publication.Empty
            assertTrue(removed)
        } finally {
            if (!removed) resolver.delete(movie.uri, null, null)
        }
    }

    @Test fun nonemptyInterruptedOutputIsNeitherPublishedNorDestroyed() {
        val movie = store.create()
        try {
            val bytes = byteArrayOf(1, 2, 3, 4)
            ParcelFileDescriptor.AutoCloseOutputStream(movie.open()).use { it.write(bytes) }
            assertEquals(Publication.Unverified, movie.finish(mode, true))
            checkNotNull(resolver.query(movie.uri, arrayOf(Media.IS_PENDING), null, null, null)).use {
                assertTrue(it.moveToFirst())
                assertEquals(1, it.getInt(0))
            }
            assertArrayEquals(bytes, resolver.openInputStream(movie.uri)?.use { it.readBytes() })
            val owner = InstrumentationRegistry.getInstrumentation().targetContext.packageName
            assertTrue(movie.uri in MovieStore(resolver).recover(owner, movie.uri).incomplete)
            val copy = store.preserve(movie.uri)
            try {
                assertArrayEquals(bytes, resolver.openInputStream(copy)?.use { it.readBytes() })
                assertArrayEquals(bytes, resolver.openInputStream(movie.uri)?.use { it.readBytes() })
            } finally {
                resolver.delete(copy, null, null)
            }
        } finally {
            resolver.delete(movie.uri, null, null)
        }
    }
}
