package app.cuelens

import android.Manifest
import android.content.ContentUris
import android.content.pm.PackageManager
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.os.ParcelFileDescriptor
import app.cuelens.engine.camera.MovieStore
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

    @Test fun captureThenDecodeVideoAndReadAac() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("allowTestRecording") == "yes")
        val context = ui.activity.applicationContext
        for (permission in listOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)) {
            assertEquals(PackageManager.PERMISSION_GRANTED, context.checkSelfPermission(permission))
        }
        val collection = Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        fun published(): Set<Long> = buildSet {
            val query = context.contentResolver.query(collection, arrayOf(Media._ID),
                "${Media.RELATIVE_PATH} = ? AND ${Media.OWNER_PACKAGE_NAME} = ? AND ${Media.IS_PENDING} = 0",
                arrayOf("Movies/CueLens/", context.packageName), null)
            checkNotNull(query).use { while (it.moveToNext()) add(it.getLong(0)) }
        }
        val before = published()
        ui.onNodeWithText(context.getString(R.string.camera)).performScrollTo().performClick()
        val record = hasContentDescription(context.getString(R.string.start_video)) and isEnabled()
        ui.waitUntil(60_000) { ui.onAllNodes(record).fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText(context.getString(R.string.mic_on)).assertIsDisplayed()
        ui.onNode(record).performClick()
        ui.waitUntil(30_000) {
            ui.onAllNodes(hasText("00:00:0", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        // Real media time is independent of the virtual Compose clock.
        android.os.SystemClock.sleep(5_000)
        ui.onNodeWithContentDescription(context.getString(R.string.stop_video)).performClick()
        ui.waitUntil(30_000) { (published() - before).isNotEmpty() }
        val uri = ContentUris.withAppendedId(collection, (published() - before).single())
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
        } finally {
            metadata.release()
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
