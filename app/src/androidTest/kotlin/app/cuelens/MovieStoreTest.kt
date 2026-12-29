package app.cuelens

import android.os.ParcelFileDescriptor
import android.provider.MediaStore.Video.Media
import androidx.test.platform.app.InstrumentationRegistry
import app.cuelens.domain.FrameRate
import app.cuelens.domain.VideoCodec
import app.cuelens.domain.VideoMode
import app.cuelens.engine.camera.MovieStore
import app.cuelens.engine.camera.Publication
import org.junit.Assert.*
import org.junit.Test

class MovieStoreTest {
    private val resolver = InstrumentationRegistry.getInstrumentation().targetContext.contentResolver
    private val store = MovieStore(resolver)
    private val mode = VideoMode("test", 1280, 720, FrameRate(30, 30), VideoCodec.AVC,
        "test", true, 5_000_000, false)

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
        } finally {
            resolver.delete(movie.uri, null, null)
        }
    }
}
