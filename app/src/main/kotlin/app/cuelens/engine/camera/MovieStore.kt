package app.cuelens.engine.camera

import android.content.ContentResolver
import android.content.ContentValues
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.os.StatFs
import android.provider.MediaStore
import android.provider.MediaStore.Video.Media
import app.cuelens.domain.VideoMode
import java.io.IOException
import java.util.UUID

enum class Publication { Saved, BelowTarget, UnexpectedFormat, MissingAudio, Empty, Unverified, Pending }

internal class MovieStore(private val resolver: ContentResolver) {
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
        val collection = Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: throw IOException("MediaStore insert")
        return PendingMovie(resolver, uri)
    }
}

internal class PendingMovie(private val resolver: ContentResolver, val uri: Uri) {
    fun open(): ParcelFileDescriptor = resolver.openFileDescriptor(uri, "rw")
        ?: throw IOException("MediaStore open")

    // Called once the writer has relinquished its descriptor. Never delete nonempty footage.
    fun finish(mode: VideoMode, audio: Boolean): Publication {
        val result = try {
            open().use { file ->
                if (file.statSize == 0L) Publication.Empty else inspect(file, mode, audio)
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

    private fun inspect(file: ParcelFileDescriptor, mode: VideoMode, audio: Boolean): Publication {
        val reader = MediaExtractor()
        try {
            reader.setDataSource(file.fileDescriptor)
            var hasVideo = false
            var hasAudio = false
            var matches = false
            var durationUs = 0L
            for (index in 0 until reader.trackCount) {
                val format = reader.getTrackFormat(index)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                reader.selectTrack(index)
                reader.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                val populated = reader.sampleTrackIndex == index && reader.sampleSize > 0
                reader.unselectTrack(index)
                if (!populated) continue
                if (mime.startsWith("video/")) {
                    val width = format.getInteger(MediaFormat.KEY_WIDTH)
                    val height = format.getInteger(MediaFormat.KEY_HEIGHT)
                    hasVideo = true
                    if (format.containsKey(MediaFormat.KEY_DURATION)) durationUs = format.getLong(MediaFormat.KEY_DURATION)
                    matches = mime == mode.codec.mime && maxOf(width, height) == mode.width &&
                        minOf(width, height) == mode.height
                } else if (mime == MediaFormat.MIMETYPE_AUDIO_AAC) {
                    hasAudio = true
                }
            }
            return when {
                !hasVideo -> Publication.Unverified
                !matches -> Publication.UnexpectedFormat
                audio && !hasAudio -> Publication.MissingAudio
                mode.missedTarget(frameCount(file), durationUs) -> Publication.BelowTarget
                else -> Publication.Saved
            }
        } finally {
            reader.release()
        }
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
