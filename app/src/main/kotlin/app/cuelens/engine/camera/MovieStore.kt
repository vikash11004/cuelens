package app.cuelens.engine.camera

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.ParcelFileDescriptor.AutoCloseInputStream
import android.os.ParcelFileDescriptor.AutoCloseOutputStream
import android.os.StatFs
import android.provider.MediaStore
import android.provider.MediaStore.Video.Media
import app.cuelens.domain.VideoMode
import app.cuelens.domain.FrameSize
import app.cuelens.domain.Framing
import app.cuelens.domain.TrackTiming
import app.cuelens.domain.VideoSample
import java.io.IOException
import java.util.UUID

enum class Publication { Saved, BelowTarget, UnexpectedFormat, MissingAudio, Empty, Unverified, Pending }

data class Movie(
    val uri: Uri,
    val frame: Framing?,
    val mime: String,
    val durationUs: Long,
    val bytes: Long,
    val fps: Double?,
    val audio: Boolean,
    val orientationWarning: Boolean,
)

internal data class Recovery(val saved: Int = 0, val latest: Movie? = null, val incomplete: List<Uri> = emptyList(), val failed: Boolean = false)

internal class MovieStore(private val resolver: ContentResolver) {
    private val collection = Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    // MediaStore is the durable list of unfinished writes. Serialize discovery with insert
    // and claim rows in-process so another screen cannot reclaim a live or finalizing take.
    companion object {
        private val active = mutableSetOf<Uri>()
        private const val EXPORTS = "Movies/CueLens/Exports/"
        private val filename = Regex("""CueLens_[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}\.mp4""")
    }

    @Suppress("DEPRECATION") // StatFs only. All file access goes through scoped MediaStore URIs.
    fun capacity(): Long {
        check(Environment.getExternalStorageState() == Environment.MEDIA_MOUNTED)
        return StatFs(Environment.getExternalStorageDirectory().path).availableBytes
    }

    fun create(): PendingMovie {
        val values = ContentValues().apply {
            put(Media.DISPLAY_NAME, "CueLens_${UUID.randomUUID()}.mp4")
            put(Media.MIME_TYPE, "video/mp4")
            put(Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/CueLens")
            put(Media.IS_PENDING, 1)
        }
        return synchronized(active) {
            val uri = resolver.insert(collection, values) ?: throw IOException("MediaStore insert")
            claim(uri)
        }
    }

    private fun claim(uri: Uri): PendingMovie {
        check(active.add(uri))
        return PendingMovie(resolver, uri) { synchronized(active) { active.remove(uri) } }
    }

    @Suppress("DEPRECATION") // API 29 has no QUERY_ARG_MATCH_PENDING.
    private fun abandoned(owner: String, only: Uri?, path: String = "Movies/CueLens/"): List<PendingMovie> = synchronized(active) {
        val columns = arrayOf(Media._ID, Media.DISPLAY_NAME)
        val selection = "${Media.OWNER_PACKAGE_NAME}=? AND ${Media.RELATIVE_PATH}=? AND ${Media.IS_PENDING}=1"
        val args = arrayOf(owner, path)
        val cursor = if (Build.VERSION.SDK_INT >= 30) {
            resolver.query(collection, columns, Bundle().apply {
                putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_ONLY)
                putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, args)
            }, null)
        } else resolver.query(MediaStore.setIncludePending(collection), columns, selection, args, null)
        val found = mutableSetOf<Uri>()
        checkNotNull(cursor).use {
            while (it.moveToNext()) {
                if (filename.matches(it.getString(1).orEmpty())) found += ContentUris.withAppendedId(collection, it.getLong(0))
            }
        }
        (found - active).filter { only == null || it == only }.map(::claim)
    }

    fun createExport(values: ContentValues): PendingMovie = synchronized(active) {
        claim(resolver.insert(collection, values) ?: throw IOException("MediaStore insert"))
    }

    private fun cleanCopies(owner: String): Boolean {
        var success = true
        for (copy in abandoned(owner, null, EXPORTS)) {
            try {
                val selection = "${Media.IS_PENDING}=1 AND ${Media.RELATIVE_PATH}=? AND ${Media.OWNER_PACKAGE_NAME}=?"
                if (resolver.delete(copy.uri, selection, arrayOf(EXPORTS, owner)) != 1) success = false
            } catch (_: RuntimeException) {
                success = false
            } finally {
                copy.releaseClaim()
            }
        }
        return success
    }

    // Use the published row itself as the index. Never persist a filename or a stale URI.
    private fun latest(owner: String): Movie? {
        val columns = arrayOf(Media._ID, Media.DISPLAY_NAME)
        val where = "${Media.OWNER_PACKAGE_NAME}=? AND ${Media.RELATIVE_PATH}=? AND ${Media.IS_PENDING}=0"
        val order = "${Media.DATE_ADDED} DESC, ${Media._ID} DESC"
        checkNotNull(resolver.query(collection, columns, where, arrayOf(owner, "Movies/CueLens/"), order)).use {
            while (it.moveToNext()) {
                if (!it.getString(1).orEmpty().endsWith(".mp4", ignoreCase = true)) continue
                val uri = ContentUris.withAppendedId(collection, it.getLong(0))
                return PendingMovie(resolver, uri) {}.published()
            }
        }
        return null
    }

    fun recover(owner: String, only: Uri? = null): Recovery {
        val rows = try { abandoned(owner, only) } catch (_: RuntimeException) { return Recovery(failed = true) }
        var latest: Movie? = null
        var saved = 0
        var failed = false
        val incomplete = mutableListOf<Uri>()
        for (row in rows) {
            when (row.finish(null, false)) {
                Publication.Pending -> failed = true
                Publication.Unverified -> incomplete += row.uri
                Publication.Empty -> Unit
                else -> { saved++; latest = row.movie }
            }
        }
        if (only == null) try {
            if (!cleanCopies(owner)) failed = true
            latest = latest(owner) ?: latest
        } catch (_: Exception) {
            failed = true
        }
        return Recovery(saved, latest, incomplete, failed)
    }

    // Called only on an explicit rescue action for a row discovered by recover().
    // Keep the original pending, even after a successful byte-for-byte local copy.
    fun preserve(source: Uri): Uri {
        val input = checkNotNull(resolver.openFileDescriptor(source, "r"))
        AutoCloseInputStream(input).use { stream ->
            val length = input.statSize
            check(length > 0 && capacity() > length + 64L * 1024 * 1024)
            val values = ContentValues().apply {
                put(Media.DISPLAY_NAME, "CueLens_${UUID.randomUUID()}.partial")
                put(Media.MIME_TYPE, "application/octet-stream")
                put(Media.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/CueLens")
                put(Media.IS_PENDING, 1)
            }
            val downloads = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val copy = resolver.insert(downloads, values) ?: throw IOException("Recovery copy")
            try {
                AutoCloseOutputStream(checkNotNull(resolver.openFileDescriptor(copy, "w"))).use {
                    check(stream.copyTo(it, 128 * 1024) == length)
                    it.fd.sync()
                }
                val ready = ContentValues().apply { put(Media.IS_PENDING, 0) }
                check(resolver.update(copy, ready, null, null) == 1)
                return copy
            } catch (failure: Exception) {
                // Only the new incomplete copy may be discarded.
                resolver.delete(copy, null, null)
                throw failure
            }
        }
    }
}

internal class PendingMovie(
    private val resolver: ContentResolver,
    val uri: Uri,
    private val release: () -> Unit,
) {
    var movie: Movie? = null
        private set
    var sample: VideoSample? = null
        private set
    var timingWarning = false
        private set

    @androidx.annotation.VisibleForTesting
    internal fun abandonForTest() = release()
    internal fun releaseClaim() = release()

    internal fun published(): Movie {
        checkNotNull(resolver.openFileDescriptor(uri, "r")).use { inspect(it, null, false, null, false) }
        return checkNotNull(movie)
    }

    fun open(): ParcelFileDescriptor = resolver.openFileDescriptor(uri, "rw")
        ?: throw IOException("MediaStore open")

    // Called once the writer has relinquished its descriptor. Never delete nonempty footage.
    fun finish(mode: VideoMode?, audio: Boolean, expected: Framing? = null): Publication = try {
        finalizeRow(mode, audio, expected)
    } finally {
        release()
    }

    private fun finalizeRow(mode: VideoMode?, audio: Boolean, expected: Framing?): Publication {
        val result = try {
            // API 29 can defer creation until the first writable open. "rw" never truncates.
            open().use { file ->
                if (file.statSize == 0L) Publication.Empty else inspect(file, mode, audio, expected)
            }
        } catch (_: IOException) {
            return Publication.Unverified
        } catch (_: RuntimeException) {
            return Publication.Unverified
        }
        return try {
            when (result) {
                Publication.Empty -> if (resolver.delete(uri, null, null) == 1) result else Publication.Pending
                Publication.Unverified -> result
                else -> {
                    val ready = ContentValues().apply { put(Media.IS_PENDING, 0) }
                    if (resolver.update(uri, ready, null, null) == 1) result else Publication.Pending
                }
            }
        } catch (_: RuntimeException) {
            Publication.Pending
        }
    }

    private fun inspect(file: ParcelFileDescriptor, mode: VideoMode?, audio: Boolean, expected: Framing?,
        verifyDecode: Boolean = true): Publication {
        val reader = MediaExtractor()
        try {
            reader.setDataSource(file.fileDescriptor)
            var video: TrackTiming? = null
            var sound: TrackTiming? = null
            var matches = false
            var frame: Framing? = null
            var videoMime = ""
            for (index in 0 until reader.trackCount) {
                val format = reader.getTrackFormat(index)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                reader.selectTrack(index)
                reader.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                try {
                    if (reader.sampleTrackIndex != index || reader.sampleSize <= 0) continue
                    val timing = TrackTiming(reader.sampleTime,
                        if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L)
                    if (mime.startsWith("video/")) {
                        val width = format.getInteger(MediaFormat.KEY_WIDTH)
                        val height = format.getInteger(MediaFormat.KEY_HEIGHT)
                        video = timing
                        videoMime = mime
                        // MP4 tracks without a rotation entry have the identity transform.
                        val degrees = format.getInteger(MediaFormat.KEY_ROTATION, 0)
                        if (degrees in 0..270 && degrees % 90 == 0 && width > 0 && height > 0) {
                            frame = Framing(FrameSize(width, height), degrees)
                        }
                        matches = mode == null || (mime == mode.codec.mime && maxOf(width, height) == mode.width &&
                            minOf(width, height) == mode.height)
                        val count = frameCount(file)
                        sample = if (count > 0 && timing.durationUs > 0) VideoSample(count, timing.durationUs)
                            else measureSamples(reader)
                    } else if (mime == MediaFormat.MIMETYPE_AUDIO_AAC) sound = timing
                } finally {
                    reader.unselectTrack(index)
                }
            }
            if (video == null) return Publication.Unverified
            if (verifyDecode && mode == null && !canDecode(file)) return Publication.Unverified
            movie = Movie(uri, frame, videoMime, video.durationUs, file.statSize, sample?.fps, sound != null,
                frame == null || expected?.matches(frame) == false)
            timingWarning = sound?.let { video.differsFrom(it) } == true
            return when {
                !matches -> Publication.UnexpectedFormat
                audio && sound == null -> Publication.MissingAudio
                sample?.let { mode?.missedTarget(it.frames, it.durationUs) } == true -> Publication.BelowTarget
                else -> Publication.Saved
            }
        } finally {
            reader.release()
        }
    }

    private fun canDecode(file: ParcelFileDescriptor): Boolean {
        val metadata = MediaMetadataRetriever()
        try {
            metadata.setDataSource(file.fileDescriptor)
            val frame = metadata.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 160, 90)
                ?: return false
            frame.recycle()
            return true
        } finally {
            metadata.release()
        }
    }

    // Bound the cost on long clips. N samples give N - 1 frame intervals.
    private fun measureSamples(reader: MediaExtractor): VideoSample? = try {
        val first = reader.sampleTime
        var last = first
        var intervals = 0L
        while (intervals < 1200 && last - first < 10_000_000 && reader.advance()) {
            last = maxOf(last, reader.sampleTime)
            intervals++
        }
        VideoSample(intervals, last - first)
    } catch (_: RuntimeException) {
        app.cuelens.core.DeviceDiagnostics.frameCountUnavailable()
        null
    }

    private fun frameCount(file: ParcelFileDescriptor): Long {
        // Optional container metadata. A missing count must never block publishing valid tracks.
        return try {
            val metadata = MediaMetadataRetriever()
            try {
                metadata.setDataSource(file.fileDescriptor)
                metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toLongOrNull() ?: 0L
            } finally {
                metadata.release()
            }
        } catch (_: RuntimeException) {
            app.cuelens.core.DeviceDiagnostics.frameCountUnavailable()
            0L
        } catch (_: IOException) {
            app.cuelens.core.DeviceDiagnostics.frameCountUnavailable()
            0L
        }
    }
}
