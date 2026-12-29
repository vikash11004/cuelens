package app.cuelens.feature

import android.content.Intent
import android.text.format.Formatter
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.cuelens.R
import app.cuelens.core.Space
import app.cuelens.engine.camera.GalleryExport
import app.cuelens.engine.camera.InsufficientSpace
import app.cuelens.engine.camera.Movie
import app.cuelens.engine.camera.movieIntent
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow

@Composable
internal fun MoviePanel(movie: Movie, close: () -> Unit) {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val scope = rememberCoroutineScope()
    val progress = remember(movie) { MutableStateFlow(0) }
    val percent by progress.collectAsState()
    var operation by remember(movie) { mutableStateOf<Job?>(null) }
    var copied by remember(movie) { mutableStateOf(false) }
    var copying by remember(movie) { mutableStateOf(false) }
    var error by remember(movie) { mutableStateOf<Int?>(null) }

    fun launch(share: Boolean) {
        error = null
        operation = scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    checkNotNull(resolver.openFileDescriptor(movie.uri, "r")).use {
                        check(it.statSize == movie.bytes)
                    }
                }
                val intent = movieIntent(movie.uri, share)
                context.startActivity(if (share) Intent.createChooser(intent, null) else intent)
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                error = R.string.open_failed
            } finally {
                operation = null
            }
        }
    }

    fun export() {
        error = null
        progress.value = 0
        copying = true
        operation = scope.launch {
            try {
                GalleryExport(resolver).copy(movie) { progress.value = it }
                copied = true
            } catch (failure: Exception) {
                if (progress.value == 100) copied = true
                else error = when (failure) {
                    is CancellationException -> R.string.copy_cancelled
                    is InsufficientSpace -> R.string.copy_space
                    else -> R.string.copy_failed
                }
            } finally {
                copying = false
                operation = null
            }
        }
    }

    CameraPanel(R.string.last_movie, close, busy = operation != null) {
        val frame = movie.frame
        if (frame != null) {
            Text("${frame.display}  ·  ${frame.display.ratio}", style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.stored_frame, frame.buffer.toString(), frame.rotation))
        }
        if (movie.orientationWarning) Text(stringResource(R.string.orientation_warning),
            color = MaterialTheme.colorScheme.error)
        val audio = if (movie.audio) "AAC" else stringResource(R.string.mic_off)
        Text("MP4  ·  ${movie.mime}  ·  $audio")
        val duration = movie.durationUs.takeIf { it > 0 }?.let { stringResource(R.string.duration, it / 1e6) }
        val rate = movie.fps?.let { stringResource(R.string.frame_rate, it) }
        Text(listOfNotNull(duration, rate, Formatter.formatFileSize(context, movie.bytes)).joinToString("  ·  "))
        Text(stringResource(R.string.saved_movie))
        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            Button(onClick = { launch(true) }, enabled = operation == null) { Text(stringResource(R.string.share_video)) }
            OutlinedButton(onClick = { launch(false) }, enabled = operation == null) {
                Text(stringResource(R.string.open_video))
            }
        }
        HorizontalDivider()
        Text(stringResource(R.string.copy_details), style = MaterialTheme.typography.bodyMedium)
        if (copied) Text(stringResource(R.string.copy_saved))
        else if (!copying) {
            OutlinedButton(onClick = ::export, enabled = operation == null) { Text(stringResource(R.string.gallery_copy)) }
        } else {
            LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth())
            TextButton(onClick = { operation?.cancel() }) { Text(stringResource(R.string.cancel) + "  ·  $percent%") }
        }
        error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
    }
}
