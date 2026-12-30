package app.cuelens

import android.os.SystemClock
import android.provider.MediaStore
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import app.cuelens.connectivity.*
import app.cuelens.domain.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

// Explicit opt-in on two disposable emulators with synthetic cameras and host audio disabled.
class RemoteCaptureTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private lateinit var studio: StudioModel
    private lateinit var prompts: PromptModel
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)
    private fun report() = studio.control.state.value.view?.report
    private fun waitFor(label: String, seconds: Int = 60, condition: () -> Boolean) {
        try {
            ui.waitUntil(seconds * 1000L) { condition() }
        } catch (timeout: ComposeTimeoutException) {
            val camera = report()?.camera
            fail("$label ${studio.state.value.phase} ${studio.state.value.problem} " +
                "${camera?.stage} ${camera?.standby} ${studio.control.state.value.ack?.answer}")
        }
    }

    private fun click(id: Int) {
        val button = hasText(context.getString(id)) and hasClickAction()
        ui.waitUntil(30000) { ui.onAllNodes(button).fetchSemanticsNodes().isNotEmpty() }
        val item = ui.onNode(button)
        if (!item.isDisplayed()) item.performScrollTo()
        item.performClick()
        ui.waitForIdle()
    }

    private fun takeCount(): Int {
        val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        return context.contentResolver.query(collection,
            arrayOf(MediaStore.MediaColumns._ID), "owner_package_name=? AND is_pending=0 AND relative_path=?",
            arrayOf(context.packageName, "Movies/CueLens/"), null)!!.use { it.count }
    }

    @Test fun authorizedControllerAndAutonomousCamera() {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("synthetic") == "yes" && args.getString("allowTestRecording") == "yes")
        val camera = args.getString("side") == "camera"
        val activity = ui.activity
        main {
            studio = activity.studio
            prompts = activity.prompts
            studio.prepare()
            prompts.open()
        }
        waitFor("prepare") { studio.state.value.pin.isNotEmpty() && prompts.loaded && !prompts.loading }
        check(studio.state.value.knownReader == null && studio.state.value.knownCamera == null)
        val local = File(context.cacheDir, "test-offer")
        val peer = File(context.cacheDir, "test-peer")
        val before = takeCount()
        val script = "Read the next line at a steady pace. ".repeat(30)
        try {
            if (peer.exists()) check(peer.delete())
            main { studio.choose(if (camera) StudioRole.Camera else StudioRole.Reader) }
            if (camera) waitFor("host") { studio.state.value.run { code != null && addresses.isNotEmpty() } }
            val state = studio.state.value
            local.writeText(if (camera) Invitation(LocalEndpoint(state.addresses.first(), state.port),
                state.pin, state.code!!).qr() else state.pin)
            waitFor("credential", 85) { peer.exists() && peer.length() >= 32 }
            val credential = peer.readText().trim()
            if (camera) {
                waitFor("identity") { studio.state.value.candidate == credential }
                main { studio.approve(credential, true) }
                waitFor("receive") { studio.state.value.incoming?.body == script }
                main { prompts.receive(studio.state.value.incoming!!) {} }
                waitFor("copy") { !prompts.loading && prompts.script.content == script }
                click(R.string.combined)
                waitFor("camera") { studio.control.mounted.value && studio.control.state.value.available }
                SystemClock.sleep(2000)
                ui.onNodeWithText(context.getString(R.string.allow_control)).performClick()
                ui.onNodeWithText(context.getString(R.string.approve)).performClick()
                waitFor("authorization") { studio.control.state.value.armed }
                waitFor("camera recording", 90) { studio.localRecording && prompts.reader.playing }
                waitFor("loss") { studio.state.value.phase == Phase.Retrying }
                assertTrue(studio.localRecording)
                waitFor("reconcile") { studio.state.value.phase == Phase.Online }
                assertTrue(studio.localRecording)
                waitFor("termination") { studio.state.value.problem == Problem.Ended }
                assertFalse(studio.control.state.value.armed)
                assertEquals(before + 2, takeCount())
            } else {
                main {
                    studio.connect(Invitation.parse(credential))
                    prompts.select(null, imported = "Remote test" to script)
                    prompts.configure(PromptStyle(seconds = 3))
                }
                waitFor("online") { report() != null && !prompts.loading && prompts.script.content == script }
                main {
                    assertFalse(studio.control.submit(Action.Start, "0"))
                    studio.send(Snapshot("Remote test", script, emptyList(), prompts.style))
                }
                click(R.string.prompter)
                waitFor("armed", 90) { report()?.run { authorized && cameraReady(this.camera) } == true }
                val index = report()!!.camera.modes.indexOfFirst { it.startsWith("1280x720 ") }
                assertTrue(index >= 0)
                send(Action.Quality, index.toString())
                waitFor("mode") { report()?.camera?.run { quality == index && standby == Standby.Ready } == true }
                send(Action.Style, Snapshot.encodeStyle(prompts.style.copy(size = 33)))
                send(Action.Start, "5")
                waitFor("cancel countdown") { report()?.camera?.stage == Stage.Countdown }
                send(Action.Stop)
                waitFor("cancelled") { report()?.camera?.stage == Stage.Idle && !studio.state.value.recording }
                send(Action.Start, "3")
                waitFor("countdown") { report()?.camera?.stage == Stage.Countdown }
                assertFalse(studio.state.value.recording)
                waitFor("read") { studio.state.value.recording && prompts.reader.playing && prompts.reader.word > 1.0 }
                val initial = report()!!
                assertTrue(initial.camera.scrolling)
                assertTrue(kotlin.math.abs(initial.camera.word - prompts.reader.word) < 3.0)
                assertTrue(initial.camera.free > 0 && initial.camera.thermal >= 0)
                send(Action.Pause)
                waitFor("pause") { report()?.camera?.stage == Stage.Paused && !prompts.reader.playing }
                SystemClock.sleep(650)
                send(Action.Resume)
                waitFor("resume") { studio.state.value.recording && prompts.reader.playing }
                main { studio.background() }
                assertNull(report())
                assertEquals(script, prompts.script.content)
                SystemClock.sleep(3000)
                main { studio.foreground() }
                waitFor("rejoin") { report()?.run { authorized && channel != initial.channel &&
                    this.camera.take == initial.camera.take && this.camera.stage == Stage.Recording &&
                    this.camera.elapsed > initial.camera.elapsed } == true }
                send(Action.Stop)
                waitFor("saved") { saved() }
                send(Action.Retake, "0")
                waitFor("second take") { report()?.camera?.run {
                    take == initial.camera.take + 1 && stage == Stage.Recording && elapsed > 2200 } == true }
                send(Action.Stop)
                waitFor("second save") { saved() }
                main { assertTrue(studio.control.submit(Action.End)) }
                waitFor("end") { studio.state.value.problem == Problem.Ended }
            }
            instrumentation.sendStatus(1, android.os.Bundle().apply { putString("stream", "studio capture passed\n") })
        } finally {
            main { studio.revoke() }
            waitFor("clear") { studio.state.value.pin.isNotEmpty() }
            if (local.exists()) check(local.delete())
            if (peer.exists()) check(peer.delete())
        }
    }

    private fun cameraReady(camera: CameraReport) = camera.combined && camera.standby == Standby.Ready
    private fun saved() = report()?.camera?.run { stage == Stage.Idle &&
        outcome in listOf(Outcome.Check, Outcome.Saved) } == true

    private fun send(action: Action, argument: String = "") {
        main { assertTrue("Submit $action", studio.control.submit(action, argument)) }
        waitFor("ack $action") { studio.control.state.value.pending == null }
        assertEquals("$action", Answer.Accepted, studio.control.state.value.ack?.answer)
    }
}
