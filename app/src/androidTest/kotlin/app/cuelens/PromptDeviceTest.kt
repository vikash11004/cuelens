package app.cuelens

import android.view.KeyEvent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.espresso.Espresso
import app.cuelens.data.PromptStore
import app.cuelens.data.settingsStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class PromptDeviceTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun standaloneEditingControlsCheckpointAndRecreation() {
        val activity = ui.activity
        val context = activity.applicationContext
        fun label(id: Int) = context.getString(id)
        fun waitFor(matcher: SemanticsMatcher) = ui.waitUntil(20_000) {
            ui.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        }
        waitFor(hasText(label(R.string.scripts)))
        ui.onNodeWithText(label(R.string.scripts)).performScrollTo().performClick()
        waitFor(hasTestTag("script-body"))
        ui.onNodeWithText(label(R.string.new_script)).performClick()
        waitFor(hasTestTag("script-body"))
        val script = "Standalone reading and position test. ".repeat(20)
        ui.onNodeWithTag("script-body").performTextReplacement(script)
        waitFor(hasText(label(R.string.autosaved)))
        Espresso.closeSoftKeyboard()
        ui.onNodeWithText(label(R.string.use_reader)).performScrollTo().performClick()
        waitFor(hasTestTag("script-page"))
        ui.onNodeWithTag("script-page").assertIsDisplayed()
        val model = ui.activity.prompts
        val original = model.style
        val slot = model.presets[3]
        try {
            ui.runOnIdle {
                model.configure(original.copy(seconds = 0, volume = true, wpm = 145,
                    horizontal = slot?.horizontal ?: false))
            }
            ui.onNodeWithContentDescription(label(R.string.prompt_settings)).performClick()
            ui.onNodeWithContentDescription(label(R.string.flip_x)).performScrollTo().performClick()
            ui.onAllNodesWithText(label(R.string.save_preset)).onLast().performScrollTo().performClick()
            ui.waitUntil(10_000) { model.presets[3] == model.style }
            val persisted = PromptStore(context.settingsStore)
            assertEquals(model.style, runBlocking { persisted.load(3) })
            ui.onNodeWithText(label(R.string.done)).performClick()
            fun press(code: Int) = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().runOnMainSync {
                assertTrue(activity.onKeyDown(code, KeyEvent(KeyEvent.ACTION_DOWN, code)))
                assertTrue(activity.onKeyUp(code, KeyEvent(KeyEvent.ACTION_UP, code)))
            }
            press(KeyEvent.KEYCODE_VOLUME_UP)
            ui.waitUntil(10_000) { model.reader.word > 0.1 }
            press(KeyEvent.KEYCODE_SPACE)
            assertFalse(model.reader.playing)
            press(KeyEvent.KEYCODE_VOLUME_DOWN)
            assertEquals(0.0, model.reader.word, .001)
            press(KeyEvent.KEYCODE_PAGE_DOWN)
            assertEquals(5.0, model.reader.word, .001)
            ui.onNodeWithTag("script-page").performTouchInput { swipeUp() }
            assertTrue(model.reader.word > 5.0)
            ui.onNodeWithContentDescription(label(R.string.restart_prompt)).performClick()
            press(KeyEvent.KEYCODE_PAGE_DOWN)
            press(KeyEvent.KEYCODE_VOLUME_UP)
            ui.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
            assertFalse(model.reader.playing)
            val checkpoint = model.reader.word
            val row = model.script
            ui.waitUntil(10_000) { runBlocking { persisted.position(row) } == checkpoint }
            assertEquals(row.id, runBlocking { persisted.selectedId() })
            assertEquals(0.0, runBlocking { persisted.position(row.copy(modifiedAtMillis = 0)) }, 0.0)
            ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
            ui.activityRule.scenario.recreate()
            waitFor(hasTestTag("script-page"))
            assertEquals(checkpoint, ui.activity.prompts.reader.word, .001)
            assertFalse(ui.activity.prompts.reader.playing)
            Espresso.pressBack()
            waitFor(hasTestTag("script-body"))
            ui.onNodeWithText(label(R.string.delete_script)).performScrollTo().performClick()
            ui.onAllNodesWithText(label(R.string.delete_script)).onLast().performClick()
            ui.waitUntil(10_000) { !model.loading && model.words.count == 0 }
            assertEquals(0.0, runBlocking { persisted.position(row) }, 0.0)
        } finally {
            ui.runOnIdle {
                model.configure(original, true)
                if (slot != null) {
                    model.configure(slot)
                    model.savePreset(3)
                    model.configure(original, true)
                }
            }
        }
    }
}
