package app.cuelens

import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import app.cuelens.engine.camera.MovieCatalog
import app.cuelens.engine.camera.MovieStore
import app.cuelens.engine.camera.Publication
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.util.UUID

class LibraryJourneyTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun renameAndRetakePreserveSource() {
        val host = ui.activity
        val catalog = MovieCatalog(host)
        val row = MovieStore(host.contentResolver).create()
        val title = "Take " + UUID.randomUUID().toString().take(8)
        val renamed = "$title final"
        fun text(id: Int) = host.getString(id)
        fun waitFor(matcher: SemanticsMatcher) = ui.waitUntil(30000) {
            ui.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        }
        try {
            val content = InstrumentationRegistry.getInstrumentation().context.assets.open("border.mp4").use { it.readBytes() }
            ParcelFileDescriptor.AutoCloseOutputStream(row.open()).use { it.write(content) }
            assertEquals(Publication.Saved, row.finish(null, true))
            runBlocking { catalog.rename(catalog.find(row.uri), title) }
            ui.onNodeWithText(text(R.string.library)).performScrollTo().performClick()
            waitFor(hasText(title))
            ui.onNodeWithText(title).performClick()
            waitFor(hasText(text(R.string.clip_rename)) and isEnabled())
            ui.onNodeWithText(text(R.string.clip_rename)).performClick()
            ui.onNode(hasSetTextAction() and hasText(title)).performTextReplacement(renamed)
            Espresso.closeSoftKeyboard()
            ui.onAllNodesWithText(text(R.string.clip_rename)).onLast().performClick()
            waitFor(hasText(renamed) and hasAnyAncestor(isDialog()))
            ui.onNodeWithText(text(R.string.retake)).performScrollTo().performClick()
            ui.onNode(hasText(text(R.string.camera)) and hasClickAction()).performClick()
            waitFor(hasText(text(R.string.camera_intro)) or hasContentDescription(text(R.string.preview)))
            assertEquals("$renamed.mp4", runBlocking { catalog.find(row.uri) }.name)
            assertArrayEquals(content, host.contentResolver.openInputStream(row.uri)!!.use { it.readBytes() })
        } finally {
            host.contentResolver.delete(row.uri, null, null)
        }
    }
}
