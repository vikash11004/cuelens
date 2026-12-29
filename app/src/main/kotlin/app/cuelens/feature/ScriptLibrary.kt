package app.cuelens.feature

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.cuelens.Destination
import app.cuelens.MainActivity
import app.cuelens.PromptModel
import app.cuelens.R
import app.cuelens.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun LibraryDialog(model: PromptModel, close: () -> Unit, start: (Destination) -> Unit) {
    var query by remember { mutableStateOf("") }
    var tab by remember { mutableIntStateOf(0) }
    var sort by remember { mutableIntStateOf(0) }
    var folder by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("") }
    var rows by remember { mutableStateOf<List<Listing>?>(null) }
    var purge by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(query, model.dirty, refresh) {
        error = false
        rows = null
        if (model.dirty) return@LaunchedEffect
        try {
            if (query.isNotEmpty()) delay(200)
            rows = model.library.search(query.trim())
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            error = true
        }
    }
    val all = rows.orEmpty().filter { (it.deleted != null) == (tab == 3) }
    val matches = all.filter {
        (tab != 1 || it.info.favorite) && (tab != 2 || it.used != null) &&
            (folder.isEmpty() || folder == it.info.folder) && (category.isEmpty() || category == it.info.category)
    }
    val sorted = when {
        tab == 3 -> matches.sortedByDescending { it.deleted }
        sort == 1 -> matches.sortedBy { it.label.lowercase() }
        sort == 2 -> matches.sortedByDescending { it.used }
        else -> matches.sortedByDescending { it.modified }
    }
    Dialog(onDismissRequest = close) {
        Surface(shape = MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Row {
                    Text(stringResource(R.string.library_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = close) { Text(stringResource(R.string.done)) }
                }
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(stringResource(R.string.search_scripts)) })
                LazyColumn(Modifier.weight(1f)) {
                    item {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(R.string.all_scripts, R.string.favorite_scripts, R.string.recent_scripts,
                                R.string.trash_scripts).forEachIndexed { i, name ->
                                FilterChip(tab == i, {
                                    tab = i
                                    sort = if (tab == 2) 2 else 0
                                    folder = ""
                                    category = ""
                                }, { Text(stringResource(name)) })
                            }
                        }
                        if (tab == 3) Text(stringResource(R.string.trash_hint))
                        else {
                            val sorts = listOf(R.string.sort_modified, R.string.sort_name, R.string.sort_recent)
                            TextButton(onClick = { sort = (sort + 1) % sorts.size }) {
                                Text(stringResource(R.string.sort_by) + " · " + stringResource(sorts[sort]))
                            }
                        }
                        Labels(R.string.choose_folder, all.map { it.info.folder }, folder) { folder = it }
                        Labels(R.string.choose_category, all.map { it.info.category }, category) { category = it }
                        when {
                            error || model.failed -> TextButton(onClick = { model.retry(); refresh++ }) {
                                Text(stringResource(R.string.reader_failed))
                            }
                            rows == null -> LinearProgressIndicator()
                            sorted.isEmpty() -> Text(stringResource(R.string.no_matches))
                        }
                    }
                    items(sorted, key = { it.id }) { item ->
                        HorizontalDivider()
                        Text((if (item.info.favorite) "★ " else "") + item.label.ifBlank { stringResource(R.string.untitled_script) },
                            Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleMedium,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        val labels = listOf(item.info.folder, item.info.category).filter { it.isNotBlank() }
                        if (labels.isNotEmpty()) Text(labels.joinToString(" · "))
                        FlowRow {
                            if (tab == 3) {
                                TextButton(onClick = { close(); model.select(item.id) }) { Text(stringResource(R.string.restore_script)) }
                                TextButton(onClick = { purge = item.id }) { Text(stringResource(R.string.purge_script)) }
                            } else {
                                TextButton(onClick = { close(); model.select(item.id) }) { Text(stringResource(R.string.edit_name)) }
                                if (item.readable) {
                                    TextButton(onClick = { model.select(item.id) { start(Destination.Prompter) } }) {
                                        Text(stringResource(R.string.read_now))
                                    }
                                    TextButton(onClick = { model.select(item.id) { start(Destination.Combined) } }) {
                                        Text(stringResource(R.string.film_now))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    purge?.let { id ->
        AlertDialog(onDismissRequest = { purge = null }, title = { Text(stringResource(R.string.purge_question)) },
            confirmButton = {
                TextButton(onClick = {
                    purge = null
                    val job = model.purge(id)
                    scope.launch { job.join(); refresh++ }
                }) { Text(stringResource(R.string.purge_script)) }
            }, dismissButton = {
                TextButton(onClick = { purge = null }) { Text(stringResource(R.string.cancel)) }
            })
    }
}

@Composable
private fun Labels(title: Int, values: List<String>, current: String, pick: (String) -> Unit) {
    val labels = (values + current).filter { it.isNotEmpty() }.distinct().sorted()
    if (labels.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) { Text(stringResource(title) + " · " + current.ifBlank { stringResource(R.string.all_scripts) }) }
        DropdownMenu(open, { open = false }) {
            (listOf("") + labels).forEach { name ->
                DropdownMenuItem(text = { Text(name.ifBlank { stringResource(R.string.all_scripts) }) },
                    onClick = { pick(name); open = false })
            }
        }
    }
}

@Composable
internal fun ScriptTools(model: PromptModel, cursor: Int, jump: (Int) -> Unit) {
    val row = model.script
    val info = row.organization
    var organize by remember { mutableStateOf(false) }
    var chapters by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val host = androidx.activity.compose.LocalActivity.current as MainActivity
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.documents { ScriptDocuments.read(context, uri) }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) model.documents(true) {
            require(uri.scheme == "content")
            checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(row.content.encodeToByteArray()) }
            null
        }
    }
    val shared = host.incoming.value
    if (shared != null && !model.busy) {
        val dismiss = { host.incoming.value = null }
        AlertDialog(onDismissRequest = dismiss, title = { Text(stringResource(R.string.shared_script)) },
            confirmButton = { TextButton(onClick = {
                dismiss()
                model.documents { ScriptDocuments.shared(context, shared) }
            }) { Text(stringResource(R.string.import_script)) } },
            dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) } })
    }
    if (model.notice != 0) AlertDialog(onDismissRequest = { model.notice = 0 },
        text = { Text(stringResource(model.notice)) }, confirmButton = {
            TextButton(onClick = { model.notice = 0 }) { Text(stringResource(R.string.done)) }
        })
    if (model.busy) Dialog(onDismissRequest = {}) {
        Surface { Text(stringResource(R.string.import_wait), Modifier.padding(20.dp)) }
    }
    var tools by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { tools = true }) { Text(stringResource(R.string.script_tools) + " ▾") }
        DropdownMenu(tools, { tools = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.organize_script)) },
                onClick = { tools = false; organize = true })
            DropdownMenuItem(text = { Text(stringResource(R.string.chapter_list)) },
                enabled = row.content.isNotBlank(), onClick = { tools = false; chapters = true })
            DropdownMenuItem(text = { Text(stringResource(R.string.duplicate_script)) },
                enabled = row.modifiedAtMillis > 0, onClick = { tools = false; model.select(null, duplicate = true) })
            DropdownMenuItem(text = { Text(stringResource(R.string.import_script)) }, onClick = {
                tools = false
                try { pick.launch(ScriptDocuments.types) }
                catch (_: android.content.ActivityNotFoundException) { model.notice = R.string.import_error }
            })
            DropdownMenuItem(text = { Text(stringResource(R.string.export_script)) },
                enabled = row.content.isNotBlank(), onClick = {
                    tools = false
                    try { save.launch("CueLens.txt") }
                    catch (_: android.content.ActivityNotFoundException) { model.notice = R.string.export_error }
                })
        }
    }
    if (organize) CameraPanel(R.string.organize_script, { organize = false }) {
        OutlinedTextField(info.folder, { if (it.length <= 80) model.edit(info = info.copy(folder = it)) },
            label = { Text(stringResource(R.string.folder_name)) }, singleLine = true)
        OutlinedTextField(info.category, { if (it.length <= 80) model.edit(info = info.copy(category = it)) },
            label = { Text(stringResource(R.string.category_name)) }, singleLine = true)
        FilterChip(info.favorite, { model.edit(info = info.copy(favorite = !info.favorite)) },
            { Text(stringResource(R.string.mark_favorite)) })
    }
    if (chapters) CameraPanel(R.string.chapter_list, { chapters = false }) {
        var title by remember { mutableStateOf("") }
        OutlinedTextField(title, { if (it.length <= 100) title = it }, singleLine = true,
            label = { Text(stringResource(R.string.chapter_name)) })
        Button(enabled = title.isNotBlank() && info.chapters.size < 250, onClick = {
            val item = Chapter(cursor, title.trim())
            model.edit(info = info.copy(chapters = (info.chapters + item).sortedBy { it.offset }))
            title = ""
        }) { Text(stringResource(R.string.chapter_add)) }
        info.chapters.forEach { item ->
            Row {
                TextButton(onClick = { jump(item.offset); chapters = false }, Modifier.weight(1f)) { Text(item.name) }
                TextButton(onClick = { model.edit(info = info.copy(chapters = info.chapters - item)) }) {
                    Text(stringResource(R.string.chapter_remove))
                }
            }
        }
    }
}
