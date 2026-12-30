package app.cuelens.feature

import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.cuelens.PromptModel
import app.cuelens.R
import app.cuelens.domain.CanvasRatio
import app.cuelens.domain.ExportPlan
import app.cuelens.domain.movieFilename
import app.cuelens.engine.camera.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.roundToInt

private enum class Edit { Rename, Retake, Delete }

@Composable
internal fun MoviePanel(movie: Movie, close: () -> Unit, removed: () -> Unit,
    retake: (Boolean) -> Unit, prompts: PromptModel? = null) {
    val context = LocalContext.current
    val catalog = remember(context) { MovieCatalog(context) }
    val scope = rememberCoroutineScope()
    val progress = remember(movie) { MutableStateFlow(0) }
    val percent by progress.collectAsState()
    var operation by remember { mutableStateOf<Job?>(null) }
    var copying by remember { mutableStateOf(false) }
    var copy by remember { mutableStateOf<Uri?>(null) }
    var error by remember { mutableStateOf<Int?>(null) }
    var clip by remember { mutableStateOf<Clip?>(null) }
    var edit by remember { mutableStateOf<Edit?>(null) }
    var name by remember { mutableStateOf("") }
    var linked by remember { mutableStateOf(false) }
    var ratio by remember { mutableStateOf(CanvasRatio.Original) }
    var zoom by remember { mutableIntStateOf(100) }
    var limit by remember { mutableStateOf<Int?>(null) }
    val plan = movie.frame?.display?.let { ExportPlan(it, ratio, zoom, limit) }
    val ready = operation == null
    LaunchedEffect(movie.uri) {
        try {
            clip = catalog.find(movie.uri)
            linked = prompts?.library?.forRetake(movie.uri.toString()) != null
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            error = R.string.clip_failed
        }
    }

    fun runAction(task: suspend () -> Unit) {
        if (operation != null) return
        error = null
        operation = scope.launch(start = CoroutineStart.LAZY) {
            try { task() }
            catch (e: Exception) {
                error = when {
                    e is CancellationException -> R.string.copy_cancelled
                    e is InsufficientSpace -> R.string.copy_space
                    e is RenderFailure -> R.string.clip_render_failed
                    copying -> R.string.copy_failed
                    edit == Edit.Rename -> R.string.clip_invalid
                    else -> R.string.open_failed
                }
                if (e is CancellationException) throw e
            } finally {
                copying = false
                operation = null
            }
        }
        operation?.start()
    }
    fun launch(uri: Uri, share: Boolean) = runAction {
        catalog.find(uri)
        val intent = movieIntent(uri, share)
        context.startActivity(if (share) Intent.createChooser(intent, null) else intent)
    }
    fun export() = runAction {
        copying = true
        progress.value = 0
        copy = VideoExport(context.applicationContext).save(movie, plan) { progress.value = it }
    }
    val preview: @Composable () -> Unit = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val output = plan?.output
            ClipImage(movie.uri, Modifier.heightIn(max = 242.dp).aspectRatio(output?.aspect ?: 1.77f), plan)
            if (output != null) Text("$output  ·  ${output.ratio}", Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.titleSmall)
            if (movie.orientationWarning) Text(stringResource(R.string.orientation_warning), color = MaterialTheme.colorScheme.error)
        }
    }
    val actions: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (plan?.copyOnly == false) Text(stringResource(R.string.clip_source_actions),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = { launch(movie.uri, false) }, enabled = ready) { Text(stringResource(R.string.open_video)) }
                FilledTonalButton(onClick = { launch(movie.uri, true) }, enabled = ready) { Text(stringResource(R.string.share_video)) }
                TextButton(onClick = { edit = Edit.Retake }, enabled = ready) { Text(stringResource(R.string.retake)) }
            }
            HorizontalDivider()
            Text(stringResource(R.string.clip_export), style = MaterialTheme.typography.titleLarge)
            if (plan != null) {
                Text(stringResource(R.string.clip_frame), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CanvasRatio.entries.forEach { option ->
                        FilterChip(option == ratio, { ratio = option; limit = null; copy = null },
                            { Text(option.size?.ratio ?: stringResource(R.string.clip_original)) }, enabled = ready)
                    }
                }
                Text(stringResource(R.string.clip_zoom) + "  ·  $zoom%", style = MaterialTheme.typography.bodyMedium)
                val slider = remember { SliderState(zoom.toFloat(), trackRange = 100f..300f) }
                val label = stringResource(R.string.clip_zoom)
                LaunchedEffect(zoom) { if (zoom == 100) slider.value = 100f }
                Slider(slider, { zoom = it.roundToInt(); copy = null },
                    Modifier.semantics { contentDescription = label }, enabled = ready)
                Text(stringResource(R.string.clip_resolution), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val full = plan.copy(limit = null).output
                    for (edge in listOf(null, 2160, 1080, 720)) {
                        if (edge != null && edge >= minOf(full.width, full.height)) continue
                        FilterChip(edge == limit, { limit = edge; copy = null }, {
                            Text(edge?.let { "${it}p" } ?: stringResource(R.string.clip_full))
                        }, enabled = ready)
                    }
                    if (zoom != 100 || limit != null || ratio != CanvasRatio.Original) TextButton(enabled = ready,
                        onClick = { zoom = 100; limit = null; ratio = CanvasRatio.Original; copy = null }) {
                        Text(stringResource(R.string.clip_reset))
                    }
                }
            }
            val direct = plan?.copyOnly != false
            Text(stringResource(if (direct) R.string.clip_copy else R.string.clip_render),
                style = MaterialTheme.typography.bodyMedium)
            if (direct) Text(stringResource(R.string.copy_details), style = MaterialTheme.typography.bodySmall)
            if (copy != null) {
                Text(stringResource(R.string.copy_saved))
                Button(onClick = { copy?.let { launch(it, true) } }, enabled = ready) { Text(stringResource(R.string.clip_share_copy)) }
            } else if (!copying) Button(onClick = ::export, enabled = ready, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(if (direct) R.string.gallery_copy else R.string.clip_render_save))
            }
            HorizontalDivider()
            Text(stringResource(R.string.clip_info), style = MaterialTheme.typography.titleMedium)
            movie.frame?.let { Text(stringResource(R.string.stored_frame, it.buffer.toString(), it.rotation)) }
            val audio = if (movie.audio) "AAC" else stringResource(R.string.mic_off)
            Text("MP4  ·  ${movie.mime}  ·  $audio")
            val duration = movie.durationUs.takeIf { it > 0 }?.let { stringResource(R.string.duration, it / 1e6) }
            val rate = movie.fps?.let { stringResource(R.string.frame_rate, it) }
            Text(listOfNotNull(duration, rate, Formatter.formatFileSize(context, movie.bytes)).joinToString("  ·  "))
            Text(stringResource(if (clip?.exported == true) R.string.copy_saved else R.string.saved_movie))
            TextButton(onClick = { edit = Edit.Delete }, enabled = ready && clip != null) {
                Text(stringResource(R.string.clip_delete), color = MaterialTheme.colorScheme.error)
            }
        }
    }

    Dialog(onDismissRequest = { if (ready) close() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.padding(12.dp).widthIn(max = 900.dp).fillMaxWidth(), shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(clip?.title() ?: stringResource(R.string.clip_detail), Modifier.weight(1f),
                        maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = {
                        name = clip?.name?.removeSuffix(".mp4").orEmpty()
                        edit = Edit.Rename
                    }, enabled = ready && clip != null) { Text(stringResource(R.string.clip_rename)) }
                    TextButton(onClick = close, enabled = ready) { Text(stringResource(R.string.done)) }
                }
                if (copying) {
                    LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth())
                    TextButton(onClick = { operation?.cancel() }) { Text(stringResource(R.string.cancel) + "  ·  $percent%") }
                }
                error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                BoxWithConstraints(Modifier.weight(1f, fill = false).fillMaxWidth()) {
                    if (maxWidth >= 620.dp) Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { preview() }
                        Box(Modifier.weight(1f).verticalScroll(rememberScrollState())) { actions() }
                    } else if (maxHeight >= 510.dp) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        preview()
                        Box(Modifier.weight(1f).verticalScroll(rememberScrollState())) { actions() }
                    } else Column(Modifier.verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        preview()
                        actions()
                    }
                }
            }
        }
    }

    edit?.let { action ->
        val label = when (action) {
            Edit.Delete -> R.string.clip_delete
            Edit.Rename -> R.string.clip_rename
            Edit.Retake -> R.string.clip_retake
        }
        AlertDialog(onDismissRequest = { if (ready) edit = null }, title = { Text(stringResource(label)) },
            text = {
                Column {
                    when (action) {
                        Edit.Delete -> Text(stringResource(R.string.clip_confirm, clip?.title().orEmpty()))
                        Edit.Rename -> OutlinedTextField(name, { name = it }, singleLine = true,
                            label = { Text(stringResource(R.string.clip_name)) }, suffix = { Text(".mp4") },
                            isError = movieFilename(name) == null)
                        Edit.Retake -> {
                            Text(stringResource(R.string.clip_keep))
                            if (linked && prompts != null) OutlinedButton(onClick = {
                                runAction {
                                    prompts.prepareRetake(movie.uri.toString())
                                    edit = null
                                    retake(true)
                                }
                            }, enabled = ready && prompts.loaded && !prompts.loading) { Text(stringResource(R.string.clip_script)) }
                        }
                    }
                    error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    runAction {
                        when (action) {
                            Edit.Delete -> { catalog.delete(checkNotNull(clip)); removed() }
                            Edit.Rename -> clip = catalog.rename(checkNotNull(clip), name)
                            Edit.Retake -> retake(false)
                        }
                        edit = null
                    }
                }, enabled = ready && (action != Edit.Rename || movieFilename(name) != null)) {
                    Text(stringResource(if (action == Edit.Retake) {
                        if (prompts == null) R.string.clip_current else R.string.camera
                    } else label))
                }
            }, dismissButton = {
                TextButton(onClick = { edit = null }, enabled = ready) { Text(stringResource(R.string.cancel)) }
            })
    }
}
