package app.cuelens

import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import app.cuelens.domain.*
import app.cuelens.engine.camera.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class ExportDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val resolver = context.contentResolver
    private val catalog = MovieCatalog(context)
    private val store = MovieStore(resolver)

    @Test fun horizontalFill() = exercise("border.mp4", CanvasRatio.Wide)
    @Test fun verticalFill() = exercise("rotated.mp4", CanvasRatio.Vertical)
    @Test fun portraitToSquare() = exercise("rotated.mp4", CanvasRatio.Square)

    @Test fun cleanupOnlyRemovesOldRenderFiles() {
        val root = java.io.File(context.cacheDir, UUID.randomUUID().toString())
        val dir = java.io.File(root, "renders")
        assertTrue(dir.mkdirs())
        val live = RenderCache.create(dir)
        val old = java.io.File.createTempFile("render-old-", ".mp4", dir)
        val other = java.io.File.createTempFile("other-", ".mp4", dir)
        try {
            RenderCache.recover(root)
            assertTrue(live.exists() && other.exists())
            assertFalse(old.exists())
        } finally {
            listOf(live, old, other, dir, root).forEach { if (it.exists()) assertTrue(it.delete()) }
        }
    }

    private fun exercise(asset: String, ratio: CanvasRatio) = runBlocking {
        val original = store.create()
        val clean = mutableListOf(original.uri)
        fun bytes(uri: Uri) = checkNotNull(resolver.openInputStream(uri)).use { it.readBytes() }
        try {
            val data = instrumentation.context.assets.open(asset).use { it.readBytes() }
            ParcelFileDescriptor.AutoCloseOutputStream(original.open()).use { it.write(data) }
            assertEquals(Publication.Saved, original.finish(null, true))
            val row = catalog.list().single { it.uri == original.uri }
            val title = "Take ${UUID.randomUUID()}"
            val renamed = catalog.rename(row, title)
            assertEquals("$title.mp4", renamed.name)
            val movie = catalog.inspect(renamed)
            val size = checkNotNull(movie.frame).display
            assertEquals(if (asset == "border.mp4") "16:9" else "9:16", size.ratio)
            val renderer = VideoExport(context)
            val direct = renderer.save(movie, ExportPlan(size, CanvasRatio.Original)) {}
            clean.add(direct)
            assertArrayEquals(data, bytes(direct))
            val plan = ExportPlan(size, ratio, 125)
            var percent = 0
            val filled = renderer.save(movie, plan) { percent = it }
            clean.add(filled)
            assertEquals(100, percent)
            val output = catalog.find(filled)
            assertTrue(output.exported)
            assertTrue(catalog.inspect(output).audio)
            val reader = MediaMetadataRetriever()
            try {
                reader.setDataSource(context, filled)
                for (time in listOf(0L, 500000L, 1000000L)) {
                    val image = checkNotNull(reader.getFrameAtTime(time, MediaMetadataRetriever.OPTION_CLOSEST))
                    assertEquals(plan.output.width, image.width)
                    assertEquals(plan.output.height, image.height)
                    for (y in 0 until image.height) for (x in 0 until image.width) {
                        if (x == 0 || y == 0 || x == image.width - 1 || y == image.height - 1) {
                            if (Color.green(image.getPixel(x, y)) < 120) fail("Unexpected border at $x,$y")
                        }
                    }
                    image.recycle()
                }
            } finally { reader.release() }
            catalog.delete(output)
            clean.remove(filled)
            assertFalse(catalog.list().any { it.uri == filled })
            assertArrayEquals(data, bytes(original.uri))
        } finally {
            clean.forEach { resolver.delete(it, null, null) }
        }
    }
}
