package app.cuelens

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import java.io.File
import android.content.ContentUris
import android.content.pm.PackageManager
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.os.ParcelFileDescriptor
import app.cuelens.engine.camera.MovieStore
import app.cuelens.connectivity.*
import app.cuelens.domain.Invitation
import app.cuelens.domain.LocalEndpoint
import app.cuelens.domain.StudioRole
import android.provider.MediaStore
import android.provider.MediaStore.Video.Media
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

// Separate opt-in run on a dedicated device. Never request permissions or start capture by default.
class CaptureSmokeTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val testId = "capture-peer-" + java.util.UUID.randomUUID()
    private var remote: StudioModel? = null
    private var host: StudioModel? = null

    // Dedicated test installations only. Never replace an existing trust record.
    private fun pair(activity: MainActivity) {
        val context = activity.applicationContext
        val camera = activity.studio
        ui.runOnUiThread { camera.prepare() }
        ui.waitUntil(10_000) { camera.state.value.pin.isNotBlank() }
        assumeTrue(camera.state.value.knownReader == null && camera.state.value.knownCamera == null)
        val reader = StudioModel(context, Trust(context, testId)) { Identity.load(testId) }
        remote = reader
        host = camera
        ui.runOnUiThread { reader.prepare(); camera.choose(StudioRole.Camera) }
        ui.waitUntil(15_000) {
            reader.state.value.pin.isNotEmpty() && camera.state.value.run { code != null && addresses.isNotEmpty() }
        }
        val offer = camera.state.value
        ui.runOnUiThread {
            reader.choose(StudioRole.Reader)
            reader.connect(Invitation(LocalEndpoint(offer.addresses.first(), offer.port), offer.pin, offer.code!!))
        }
        ui.waitUntil(15_000) { camera.state.value.candidate == reader.state.value.pin }
        ui.runOnUiThread { camera.approve(reader.state.value.pin, true) }
        ui.waitUntil(15_000) { reader.state.value.phase == Phase.Online }
    }

    @org.junit.After fun closeStudio() {
        val camera = host ?: return
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            remote?.disconnect()
            camera.revoke()
        }
        ui.waitUntil(10_000) { camera.state.value.pin.isNotEmpty() && camera.state.value.knownReader == null }
        java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(testId) }
        InstrumentationRegistry.getInstrumentation().targetContext.deleteSharedPreferences(testId)
    }

    @Test fun captureThenDecodeVideoAndReadAac() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("allowTestRecording") == "yes")
        val activity = ui.activity
        val context = activity.applicationContext
        for (permission in listOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)) {
            assertEquals(PackageManager.PERMISSION_GRANTED, context.checkSelfPermission(permission))
        }
        val collection = Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val args = InstrumentationRegistry.getArguments()
        val synthetic = args.getString("synthetic") == "yes"
        fun published(path: String = "Movies/CueLens/"): Set<Long> = buildSet {
            val query = context.contentResolver.query(collection, arrayOf(Media._ID),
                "${Media.RELATIVE_PATH} = ? AND ${Media.OWNER_PACKAGE_NAME} = ? AND ${Media.IS_PENDING} = 0",
                arrayOf(path, context.packageName), null)
            checkNotNull(query).use { while (it.moveToNext()) add(it.getLong(0)) }
        }
        val exportPath = "Movies/CueLens/Exports/"
        val existingCopies = published(exportPath)
        val prompting = args.getString("prompt") == "yes"
        if (synthetic && prompting && args.getString("studioLoss") == "yes") pair(activity)
        val camera = hasText(context.getString(if (prompting) R.string.scripts else R.string.camera))
        ui.waitUntil(15_000) { ui.onAllNodes(camera).fetchSemanticsNodes().isNotEmpty() }
        ui.onNode(camera).performScrollTo().performClick()
        if (prompting) {
            ui.waitUntil(15_000) { ui.onAllNodesWithTag("script-body").fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithText(context.getString(R.string.new_script)).performClick()
            ui.waitUntil(15_000) { ui.onAllNodesWithTag("script-body").fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithTag("script-body").performTextReplacement("CueLens clean frame test. ".repeat(16))
            androidx.test.espresso.Espresso.closeSoftKeyboard()
            ui.waitUntil(5_000) {
                androidx.core.view.ViewCompat.getRootWindowInsets(activity.window.decorView)
                    ?.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime()) == false
            }
            ui.onNodeWithText(context.getString(R.string.use_camera)).performScrollTo().performClick()
        }
        val record = hasContentDescription(context.getString(R.string.start_video)) and isEnabled()
        val options = hasContentDescription(context.getString(R.string.video_options)) and isEnabled()
        ui.waitUntil(60_000) { ui.onAllNodes(options).fetchSemanticsNodes().isNotEmpty() }
        if (args.getString("front") == "yes") {
            ui.onNodeWithContentDescription(context.getString(R.string.switch_lens)).performClick()
            ui.onNodeWithText(context.getString(R.string.front), substring = true).assertExists()
        }
        if (synthetic) {
            ui.onNode(options).performScrollTo().performClick()
            ui.onAllNodes(hasText("720p", substring = true) and hasClickAction()).onLast()
                .performScrollTo().performClick()
            if (prompting) {
                val prompts = activity.prompts
                val initial = prompts.style
                try {
                    ui.onNodeWithContentDescription(context.getString(R.string.move_prompt))
                        .performTouchInput { swipe(center, center.copy(y = center.y + 90f)) }
                    ui.waitUntil(5_000) { prompts.style.overlay.y > initial.overlay.y }
                    ui.onNodeWithContentDescription(context.getString(R.string.resize_prompt))
                        .performTouchInput { swipe(center, center.copy(x = center.x - 90f)) }
                    ui.waitUntil(5_000) { prompts.style.overlay.width < initial.overlay.width }
                } finally {
                    ui.runOnUiThread { prompts.configure(initial, true) }
                }
            }
            ui.runOnUiThread {
                val overlay = View(ui.activity).apply { setBackgroundColor(Color.MAGENTA) }
                ui.activity.addContentView(overlay, FrameLayout.LayoutParams(160, 160, Gravity.CENTER))
            }
        }
        ui.waitUntil(60_000) { ui.onAllNodes(record).fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText(context.getString(R.string.mic_on)).assertIsDisplayed()
        val before = published()
        val promptReader = if (prompting) activity.prompts.reader else null
        if (prompting) {
            val start = ui.onNode(record).fetchSemanticsNode()
                .config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!
            InstrumentationRegistry.getInstrumentation().runOnMainSync { assertTrue(start()) }
        } else ui.onNode(record).performClick()
        ui.waitUntil(30_000) {
            // A scrolling canvas has no idle frame. Avoid waiting for Espresso idle during motion.
            if (promptReader != null) promptReader.playing && promptReader.word > 0.1
            else ui.onAllNodes(hasText("00:00:0", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        // Real media time is independent of the virtual Compose clock.
        val rotate = args.getString("rotateDuring") == "yes"
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        try {
            android.os.SystemClock.sleep(2_000)
            remote?.let { peer ->
                ui.waitUntil(10_000) { peer.state.value.recording }
                InstrumentationRegistry.getInstrumentation().runOnMainSync { peer.disconnect() }
                ui.waitUntil(10_000) { activity.studio.state.value.phase == Phase.Retrying }
                assertTrue(activity.studio.localRecording)
            }
            val firstWord = promptReader?.word ?: 0.0
            if (prompting) assertTrue(firstWord > 0)
            if (rotate) {
                val display = activity.window.decorView.display
                val initial = display.rotation
                assertTrue(automation.setRotation((initial + 1) % 4))
                ui.waitUntil(10_000) { display.rotation != initial }
                if (synthetic && !prompting) {
                    // The emulated phone has a portrait natural orientation.
                    ui.waitUntil(15_000) {
                        val bounds = ui.onNodeWithContentDescription(context.getString(R.string.preview))
                            .fetchSemanticsNode().boundsInRoot
                        val aspect = if (display.rotation % 2 == 0) 9f / 16 else 16f / 9
                        kotlin.math.abs(bounds.width / bounds.height - aspect) < .01f
                    }
                }
            }
            android.os.SystemClock.sleep(3_000)
            if (promptReader != null) {
                assertTrue("Reader did not advance after rotation", promptReader.word > firstWord)
                if (remote != null) assertTrue(activity.studio.localRecording)
                InstrumentationRegistry.getInstrumentation().runOnMainSync {
                    activity.onBackPressedDispatcher.onBackPressed()
                }
                ui.waitUntil(10_000) { !promptReader.playing }
            } else ui.onNodeWithContentDescription(context.getString(R.string.stop_video)).performClick()
            ui.waitUntil(30_000) { (published() - before).isNotEmpty() }
        } finally {
            if (rotate) automation.setRotation(android.app.UiAutomation.ROTATION_UNFREEZE)
        }
        val uri = ContentUris.withAppendedId(collection, (published() - before).single())
        if (synthetic) assertEquals(uri, MovieStore(context.contentResolver).recover(context.packageName).latest?.uri)
        if (prompting) {
            val link = kotlinx.coroutines.runBlocking { activity.prompts.library.association(uri.toString()) }
            assertEquals(activity.prompts.script.id, link?.scriptId)
            assertEquals(activity.prompts.script.modifiedAtMillis, link?.revision)
        }
        val reader = MediaExtractor()
        try {
            reader.setDataSource(context, uri, null)
            val tracks = (0 until reader.trackCount).map { index ->
                reader.selectTrack(index)
                reader.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                assertTrue(reader.sampleSize > 0)
                reader.unselectTrack(index)
                reader.getTrackFormat(index).getString(MediaFormat.KEY_MIME)
            }
            assertEquals(2, tracks.size)
            assertTrue(MediaFormat.MIMETYPE_AUDIO_AAC in tracks)
            assertTrue(MediaFormat.MIMETYPE_VIDEO_AVC in tracks || MediaFormat.MIMETYPE_VIDEO_HEVC in tracks)
        } finally {
            reader.release()
        }
        val metadata = MediaMetadataRetriever()
        try {
            metadata.setDataSource(context, uri)
            assertTrue(checkNotNull(metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)).toLong() > 0)
            val frame = checkNotNull(metadata.getFrameAtTime(0))
            assertTrue(frame.width > 0 && frame.height > 0)
            frame.recycle()
            if (synthetic) {
                val duration = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
                val ratio = args.getString("ratio")
                for (part in 1..3) {
                    val sample = checkNotNull(metadata.getFrameAtTime(duration * 1000 * part / 4,
                        MediaMetadataRetriever.OPTION_CLOSEST))
                    if (ratio != null) assertEquals(ratio, app.cuelens.domain.FrameSize(sample.width, sample.height).ratio)
                    var magenta = 0
                    for (y in 0 until sample.height step 4) for (x in 0 until sample.width step 4) {
                        val pixel = sample.getPixel(x, y)
                        if (Color.red(pixel) > 200 && Color.blue(pixel) > 200 && Color.green(pixel) < 60) magenta++
                    }
                    assertTrue("UI marker found in decoded video", magenta < 100)
                    if (part == 2) File(context.cacheDir, "synthetic.jpg").outputStream().use {
                        assertTrue(sample.compress(Bitmap.CompressFormat.JPEG, 90, it))
                    }
                    sample.recycle()
                }
            }
        } finally {
            metadata.release()
        }
        ui.waitUntil(30_000) {
            ui.onAllNodesWithText(context.getString(R.string.last_movie)).fetchSemanticsNodes().isNotEmpty()
        }
        ui.onNodeWithText(context.getString(R.string.last_movie)).performClick()
        if (prompting) ui.runOnIdle { assertFalse(ui.activity.prompts.reader.playing) }
        ui.onNodeWithText(context.getString(R.string.orientation_warning)).assertDoesNotExist()
        ui.onNodeWithText(context.getString(R.string.gallery_copy)).performScrollTo().performClick()
        ui.waitUntil(30_000) {
            ui.onAllNodesWithText(context.getString(R.string.copy_saved)).fetchSemanticsNodes().isNotEmpty()
        }
        val copy = ContentUris.withAppendedId(collection, (published(exportPath) - existingCopies).single())
        try {
            fun digest(video: android.net.Uri): ByteArray {
                val hash = java.security.MessageDigest.getInstance("SHA-256")
                checkNotNull(context.contentResolver.openInputStream(video)).use {
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = it.read(buffer)
                        if (n < 0) break
                        hash.update(buffer, 0, n)
                    }
                }
                return hash.digest()
            }
            assertArrayEquals(digest(uri), digest(copy))
        } finally {
            context.contentResolver.delete(copy, null, null)
        }
        // Emulate loss of process state after muxing. Keep the real take intact.
        val resolver = context.contentResolver
        val store = MovieStore(resolver)
        val row = store.create()
        try {
            checkNotNull(resolver.openInputStream(uri)).use { input ->
                ParcelFileDescriptor.AutoCloseOutputStream(row.open()).use { input.copyTo(it) }
            }
            assertEquals(0, store.recover(context.packageName, row.uri).saved)
            row.abandonForTest()
            assertEquals(1, MovieStore(resolver).recover(context.packageName, row.uri).saved)
            assertEquals(0, store.recover(context.packageName, row.uri).saved)
        } finally {
            resolver.delete(row.uri, null, null)
        }
    }
}
