package app.cuelens.feature

import android.content.ContentResolver
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.text.format.DateUtils
import android.text.format.Formatter
import android.util.Size
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.cuelens.*
import app.cuelens.R
import app.cuelens.core.glass
import app.cuelens.domain.ExportPlan
import app.cuelens.engine.camera.*
import kotlinx.coroutines.*
import java.text.DateFormat
import java.util.Date

private val pictures = Dispatchers.IO.limitedParallelism(2)

internal fun Clip.title(): String = if (name.matches(Regex("CueLens_[0-9a-f-]{36}\\.mp4")))
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(added))
    else name.removeSuffix(".mp4")

@Composable
internal fun ClipImage(uri: Uri, modifier: Modifier, plan: ExportPlan? = null) {
    val resolver = LocalContext.current.contentResolver
    var failed by remember(uri) { mutableStateOf(false) }
    val preview by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, uri, plan != null) {
        try {
            value = withContext(pictures) {
                if (plan == null) resolver.loadThumbnail(uri, Size(420, 300), null).asImageBitmap()
                else frame(resolver, uri)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            failed = true
        }
    }
    Box(modifier.clip(RoundedCornerShape(15.dp)).background(Color(0xFF171B34)), contentAlignment = Alignment.Center) {
        val image = preview
        if (image != null) Image(image, null, Modifier.fillMaxSize().graphicsLayer {
            scaleX = (plan?.zoom ?: 100) / 100f
            scaleY = scaleX
        }, contentScale = ContentScale.Crop)
        else if (failed) Text(stringResource(R.string.clip_frame_failed), Modifier.padding(10.dp), color = Color.White)
        else CircularProgressIndicator(Modifier.size(22.dp), color = Color.White)
    }
}

private fun frame(resolver: ContentResolver, uri: Uri) =
    checkNotNull(resolver.openFileDescriptor(uri, "r")).use { file ->
        val reader = MediaMetadataRetriever()
        try {
            reader.setDataSource(file.fileDescriptor)
            checkNotNull(reader.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 960, 960))
                .asImageBitmap()
        } finally { reader.release() }
    }

@Composable
internal fun MediaLibrary(host: MainActivity, posture: Posture, back: () -> Unit, open: (Destination) -> Unit) {
    val catalog = remember(host) { MovieCatalog(host) }
    val prompts = host.prompts
    LaunchedEffect(prompts) { prompts.open() }
    var version by remember { mutableIntStateOf(0) }
    var rows by remember { mutableStateOf<List<Clip>?>(null) }
    var error by remember { mutableStateOf<Int?>(null) }
    var selected by remember { mutableStateOf<Clip?>(null) }
    var movie by remember { mutableStateOf<Movie?>(null) }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        version++
        onPauseOrDispose {}
    }
    LaunchedEffect(version) {
        error = null
        try { rows = catalog.list() }
        catch (e: Exception) {
            if (e is CancellationException) throw e
            error = R.string.clip_list_failed
        }
    }
    LaunchedEffect(selected) {
        movie = null
        val clip = selected ?: return@LaunchedEffect
        try { movie = catalog.inspect(clip) }
        catch (e: Exception) {
            if (e is CancellationException) throw e
            error = R.string.clip_failed
            selected = null
        }
    }
    val items = remember(rows, filter, query, sort) {
        val matches = rows.orEmpty().filter {
            (filter == 0 || (filter == 2) == it.exported) &&
                (it.name.contains(query.trim(), true) || it.title().contains(query.trim(), true))
        }
        when (sort) {
            1 -> matches.sortedByDescending { it.duration }
            2 -> matches.sortedByDescending { it.bytes }
            else -> matches
        }
    }
    SafeArea(posture) {
        LazyVerticalGrid(GridCells.Adaptive(156.dp), Modifier.align(Alignment.TopCenter)
            .widthIn(max = 1160.dp).fillMaxSize(), contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Header(Destination.Library, back)
                    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().glass(MaterialTheme.shapes.medium),
                        placeholder = { Text(stringResource(R.string.clip_search)) }, singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Color.Transparent))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(R.string.clip_all, R.string.clip_takes, R.string.clip_exports).forEachIndexed { i, id ->
                            FilterChip(filter == i, { filter = i }, { Text(stringResource(id)) })
                        }
                        val order = listOf(R.string.clip_date, R.string.clip_length, R.string.clip_size)
                        TextButton(onClick = { sort = (sort + 1) % order.size }) { Text("↓ " + stringResource(order[sort])) }
                    }
                    if (error != null) {
                        Text(stringResource(checkNotNull(error)), color = MaterialTheme.colorScheme.error)
                        Button(onClick = { version++ }) { Text(stringResource(R.string.retry)) }
                    } else if (rows == null || selected != null && movie == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else if (items.isEmpty()) {
                        Column(Modifier.fillMaxWidth().glass().padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            ModeSymbol(R.drawable.library, Color(0xFF638AFF), Color(0xFF4F38CA), true)
                            Text(stringResource(if (rows.isNullOrEmpty()) R.string.clip_empty else R.string.clip_no_matches))
                            Button(onClick = { open(Destination.Camera) }) { Text(stringResource(R.string.camera)) }
                        }
                    }
                }
            }
            items(items, key = { it.uri.toString() }) { clip ->
                Column(Modifier.glass().clickable { selected = clip }.padding(9.dp)) {
                    Box {
                        ClipImage(clip.uri, Modifier.fillMaxWidth().aspectRatio(1.28f))
                        Text(DateUtils.formatElapsedTime(clip.duration / 1000), Modifier.align(Alignment.BottomEnd)
                            .padding(6.dp).background(Color.Black.copy(.72f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 7.dp, vertical = 3.dp), color = Color.White,
                            style = MaterialTheme.typography.bodySmall)
                    }
                    Text(clip.title(), Modifier.padding(top = 9.dp, start = 4.dp), maxLines = 1,
                        overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(if (clip.exported) R.string.clip_exports else R.string.clip_original) +
                        " · " + Formatter.formatShortFileSize(host, clip.bytes), Modifier.padding(4.dp),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    movie?.let { current ->
        fun close() { movie = null; selected = null; version++ }
        MoviePanel(current, ::close, removed = ::close, retake = { linked ->
            close()
            open(if (linked) Destination.Combined else Destination.Camera)
        }, prompts = prompts)
    }
}
