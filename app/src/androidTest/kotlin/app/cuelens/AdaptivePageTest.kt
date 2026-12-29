package app.cuelens

import android.graphics.Rect
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.cuelens.core.AdaptivePage
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import app.cuelens.core.safePanes
import org.junit.Rule
import org.junit.Test

class AdaptivePageTest {
    @get:Rule val ui = createComposeRule()

    private fun checkSeparation(vertical: Boolean) {
        ui.setContent {
            androidx.compose.foundation.layout.BoxWithConstraints(
                androidx.compose.ui.Modifier.fillMaxSize(),
            ) {
                val w = constraints.maxWidth
                val h = constraints.maxHeight
                val hinge = if (vertical) Rect(w / 2 - 10, 0, w / 2 + 10, h)
                    else Rect(0, h / 2 - 10, w, h / 2 + 10)
                AdaptivePage(listOf(hinge), header = {}, first = { Text("First") }, second = { Text("Second") })
            }
        }
        val bounds = ui.onRoot().fetchSemanticsNode().boundsInRoot
        val first = ui.onNodeWithText("First").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val second = ui.onNodeWithText("Second").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        if (vertical) {
            assertTrue(first.right <= bounds.center.x - 10)
            assertTrue(second.left >= bounds.center.x + 10)
        } else {
            assertTrue(first.bottom <= bounds.center.y - 10)
            assertTrue(second.top >= bounds.center.y + 10)
        }
    }

    @Test fun separatingBookHinge() = checkSeparation(true)
    @Test fun separatingTabletopHinge() = checkSeparation(false)

    @Test fun multipleSeparatingFoldsDoNotOverlapContent() {
        val panels = safePanes(1200, 800, listOf(Rect(390, 0, 410, 800), Rect(820, 0, 820, 800)))
        assertEquals(listOf(Rect(0, 0, 390, 800), Rect(410, 0, 820, 800), Rect(820, 0, 1200, 800)), panels)
    }
}
