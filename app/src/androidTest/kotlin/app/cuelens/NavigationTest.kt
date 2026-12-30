package app.cuelens

import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.espresso.Espresso
import app.cuelens.data.DevicePreferences
import app.cuelens.data.settingsStore
import app.cuelens.domain.Appearance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class NavigationTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun venaStudioHasOneEntryPerModeAndOpensTheCombinedEditor() {
        val context = ui.activity
        assertEquals("vena", context.getString(R.string.app_name))
        for (mode in Destination.entries.filter { it != Destination.Settings }) {
            ui.onNodeWithText(context.getString(mode.title)).performScrollTo().assertIsDisplayed().assertHasClickAction()
        }
        ui.onNodeWithText(context.getString(R.string.studio_cta)).performScrollTo().performClick()
        ui.waitUntil(20_000) {
            ui.onAllNodes(hasTestTag("script-body") or hasText(context.getString(R.string.camera_intro)) or
                hasContentDescription(context.getString(R.string.preview))).fetchSemanticsNodes().isNotEmpty()
        }
        Espresso.pressBack()
        ui.onNodeWithText("vena").assertExists()
    }

    @Test fun pairingExplainsBothRolesWithoutStartingNetworkActivity() {
        val activity = ui.activity
        ui.onNodeWithText(activity.getString(R.string.pairing)).performScrollTo().performClick()
        ui.onNodeWithText(activity.getString(R.string.camera_role)).performScrollTo().assertIsDisplayed()
        ui.onNodeWithText(activity.getString(R.string.reader_role)).performScrollTo().assertIsDisplayed()
        ui.onNodeWithText(activity.getString(R.string.help_title)).performScrollTo().performClick()
        ui.onNodeWithText(activity.getString(R.string.help_text)).assertExists()
        assertEquals(null, activity.studio.state.value.role)
        assertEquals(0, activity.studio.state.value.port)
    }

    @Test fun cameraExplainsAccessBeforeAnySystemPrompt() {
        val context = ui.activity
        org.junit.Assume.assumeTrue(context.checkSelfPermission(android.Manifest.permission.CAMERA) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED)
        ui.onNodeWithText(context.getString(R.string.camera)).performScrollTo().performClick()
        ui.onNodeWithText(context.getString(R.string.camera_intro)).performScrollTo().assertIsDisplayed()
        ui.onNodeWithText(context.getString(R.string.grant_camera)).performScrollTo().assertIsDisplayed()
        ui.onNodeWithContentDescription(context.getString(R.string.start_video)).assertDoesNotExist()
        Espresso.pressBack()
        ui.onNodeWithContentDescription(context.getString(R.string.settings)).assertExists()
    }

    @Test fun settingsControlsHaveAccessibleLabelsAndRoles() {
        val context = ui.activity
        val button = SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, Role.Button)
        ui.onNode(hasContentDescription(context.getString(R.string.settings)) and button).performClick()
        val radio = SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, Role.RadioButton)
        ui.onAllNodes(radio and hasClickAction()).assertCountEquals(3)
        ui.onNode(hasText(context.getString(R.string.choose_text)) and button)
            .performScrollTo().assertIsDisplayed()
    }

    @Test fun everyFutureDestinationExplainsAvailabilityAndReturnsHome() {
        val context = ui.activity
        ui.onAllNodesWithText(context.getString(R.string.unavailable)).assertCountEquals(1)
        listOf(Destination.Library).forEachIndexed { index, item ->
            val name = context.getString(item.title)
            ui.onNodeWithText(name).performScrollTo().performClick()
            ui.onNodeWithText(context.getString(R.string.missing, name)).performScrollTo().assertIsDisplayed()
            if (index % 2 == 0) Espresso.pressBack()
            else ui.onNodeWithContentDescription(context.getString(R.string.back)).performScrollTo().performClick()
            ui.onNodeWithContentDescription(context.getString(R.string.settings)).assertExists()
        }
    }

    @Test fun themePersistsAndSettingsSurvivesRecreation() {
        val context = ui.activity.applicationContext
        val preferences = DevicePreferences(context.settingsStore)
        val original = runBlocking { preferences.theme.first().appearance }
        val value = if (original == Appearance.Dark) Appearance.Light else Appearance.Dark
        val name = context.getString(if (value == Appearance.Dark) R.string.dark else R.string.light)
        try {
            ui.onNodeWithContentDescription(context.getString(R.string.settings)).performClick()
            ui.onNodeWithText(name).performScrollTo().performClick()
            ui.waitUntil(10_000) {
                ui.onAllNodes(hasText(name) and isSelected()).fetchSemanticsNodes().isNotEmpty()
            }
            assertEquals(value, runBlocking { preferences.theme.first().appearance })
            ui.activityRule.scenario.recreate()
            ui.onNodeWithText(name).assertIsSelected()
            val permissions = app.cuelens.core.Permissions(ui.activity)
            val granted = app.cuelens.core.DevicePermission.entries.count {
                permissions.status(it) == app.cuelens.domain.Access.Granted
            }
            ui.onAllNodesWithText(context.getString(R.string.allowed)).assertCountEquals(granted)
            ui.onAllNodesWithText(context.getString(R.string.denied)).assertCountEquals(2 - granted)
        } finally {
            runBlocking { preferences.setAppearance(original) }
        }
    }
}
