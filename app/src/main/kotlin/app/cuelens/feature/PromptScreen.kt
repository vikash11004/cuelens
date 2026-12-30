package app.cuelens.feature

import android.content.ClipboardManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.cuelens.domain.StudioRole
import app.cuelens.*
import app.cuelens.R
import app.cuelens.core.*
import app.cuelens.domain.Stage

@Composable
internal fun PromptScreen(
    target: Destination, model: PromptModel, permissions: Permissions, posture: Posture, back: () -> Unit,
) {
    LaunchedEffect(model) { model.open() }
    var mode by rememberSaveable { mutableStateOf(target) }
    var editor by rememberSaveable { mutableStateOf(target == Destination.Scripts) }
    fun leave() {
        model.checkpoint()
        if (!editor && target == Destination.Scripts) editor = true else back()
    }
    BackHandler { leave() }
    LifecycleResumeEffect(model) {
        onPauseOrDispose { model.checkpoint() }
    }
    if (!model.loaded || model.loading) {
        AdaptivePage(posture.hinges, header = { Header(target, back) }, first = {
            if (model.failed) {
                Text(stringResource(R.string.read_database))
                Button(onClick = model::retry) { Text(stringResource(R.string.retry)) }
            } else CircularProgressIndicator()
        })
        return
    }
    if (editor || model.words.count == 0) {
        LaunchedEffect(Unit) { editor = true }
        ScriptEditor(model, target, posture, back) {
            model.checkpoint()
            mode = it
            editor = false
        }
    } else if (mode == Destination.Combined) {
        CameraScreen(permissions, posture, ::leave, model) { editor = true }
    } else {
        CueTheme(isDark = true) {
            val studio = (LocalActivity.current as MainActivity).studio
            val link by studio.state.collectAsStateWithLifecycle()
            val paired = link.role == StudioRole.Reader && link.peer != null
            val control by studio.control.state.collectAsStateWithLifecycle()
            val remote = control.view.takeIf { paired }
            val stage = remote?.camera?.stage ?: Stage.Idle
            var sync by remember(model.reader) { mutableIntStateOf(0) }
            val speed = followCamera(model, remote, sync)
            PromptSession(model, stage, followSpeed = speed)
            var hide by rememberSaveable { mutableStateOf(false) }
            ReaderBars(hide)
            CompositionLocalProvider(LocalContentColor provides Color.White) {
                SafeArea(posture) {
                    Column(Modifier.fillMaxSize().background(Color.Black)) {
                        if (!hide) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.weight(1f)) { Header(Destination.Prompter, ::leave) }
                                TextButton(onClick = { hide = true }) { Text(stringResource(R.string.hide_controls)) }
                            }
                        }
                        Box(Modifier.fillMaxWidth().weight(1f)) {
                            PromptCanvas(model, Modifier.fillMaxSize().testTag("script-page"))
                            Countdown(model.reader.countdown, Modifier.align(Alignment.Center))
                            RemoteCountdown(remote, Modifier.align(Alignment.Center))
                            if (hide) TextButton(onClick = { hide = false }, modifier = Modifier.align(Alignment.BottomEnd),
                                colors = ButtonDefaults.textButtonColors(containerColor = Color.Black.copy(alpha = .75f))) {
                                Text(stringResource(R.string.show_controls))
                            }
                        }
                        if (paired) RemoteBar(studio, model)
                        if (!hide) PromptControls(model, stage, speed, if (paired) ({ sync++ }) else null) {
                            editor = true
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderBars(hidden: Boolean) {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window, hidden) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        val status = controller.isAppearanceLightStatusBars
        val navigation = controller.isAppearanceLightNavigationBars
        val behavior = controller.systemBarsBehavior
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
        if (hidden) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (hidden) controller.show(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior = behavior
            controller.isAppearanceLightStatusBars = status
            controller.isAppearanceLightNavigationBars = navigation
        }
    }
}

@Composable
internal fun Countdown(seconds: Int, modifier: Modifier) {
    if (seconds > 0) Text(seconds.toString(), modifier.background(Color.Black.copy(alpha = .8f),
        MaterialTheme.shapes.medium).padding(Space.md), style = MaterialTheme.typography.headlineLarge,
        color = Color.White)
}

@Composable
private fun SafeArea(posture: Posture, body: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentAlignment = AbsoluteAlignment.TopLeft) {
        val pane = safePanes(constraints.maxWidth, constraints.maxHeight, posture.hinges)
            .maxBy { it.width().toLong() * it.height() }
        with(LocalDensity.current) {
            Box(Modifier.absoluteOffset(pane.left.toDp(), pane.top.toDp())
                .size(pane.width().toDp(), pane.height().toDp()).safeDrawingPadding()) { body() }
        }
    }
}

@Composable
private fun ScriptEditor(model: PromptModel, target: Destination, posture: Posture,
    back: () -> Unit, start: (Destination) -> Unit) {
    val context = LocalContext.current
    val row = model.script
    var library by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Int?>(null) }
    var field by remember(row.id) { mutableStateOf(TextFieldValue(row.content)) }
    fun update(next: TextFieldValue) {
        if (next.text.length > 100_000) {
            message = R.string.script_limit
            return
        }
        message = null
        field = next
        if (row.content != next.text) model.edit(content = next.text)
    }
    SafeArea(posture) {
        Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState())
            .padding(horizontal = Space.md), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Header(target, back)
            FlowRow(Modifier.fillMaxWidth(), itemVerticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { model.checkpoint(); library = true }) { Text(stringResource(R.string.library_title)) }
                TextButton(onClick = { model.select(null) }) { Text(stringResource(R.string.new_script)) }
                TextButton(onClick = { confirm = true }, enabled = row.modifiedAtMillis > 0) {
                    Text(stringResource(R.string.delete_script))
                }
                ScriptTools(model, field.selection.start) { position ->
                    field = field.copy(selection = TextRange(position.coerceIn(0, field.text.length)))
                }
            }
            OutlinedTextField(row.title, {
                if (it.length <= 160) {
                    message = null
                    model.edit(title = it)
                } else message = R.string.title_limit
            },
                Modifier.fillMaxWidth().testTag("script-title"), singleLine = true,
                label = { Text(stringResource(R.string.script_title)) })
            OutlinedTextField(field, ::update, Modifier.fillMaxWidth().heightIn(min = 202.dp, max = 360.dp)
                .testTag("script-body"), label = { Text(stringResource(R.string.script_body)) })
            FlowRow(itemVerticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = {
                    try {
                        val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
                        val value = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text
                        if (value.isNullOrEmpty()) message = R.string.no_clip
                        else {
                            val i = field.selection.min
                            update(TextFieldValue(field.text.replaceRange(i, field.selection.max, value),
                                TextRange(i + value.length)))
                        }
                    } catch (_: SecurityException) { message = R.string.no_clip }
                }) { Text(stringResource(R.string.paste_script)) }
                Text(stringResource(R.string.characters, row.content.codePointCount(0, row.content.length)) + " · ",
                    style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.read_time, model.words.count, model.words.duration(model.style.wpm)),
                    style = MaterialTheme.typography.bodyMedium)
            }
            message?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
            if (model.failed) TextButton(onClick = model::retry) { Text(stringResource(R.string.reader_failed)) }
            else if (row.modifiedAtMillis > 0) Text(stringResource(if (model.dirty) R.string.saving else R.string.autosaved),
                style = MaterialTheme.typography.bodyMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                val first = if (target == Destination.Combined) Destination.Combined else Destination.Prompter
                for (mode in listOf(first, if (first == Destination.Combined) Destination.Prompter else Destination.Combined)) {
                    Button(onClick = { start(mode) }, enabled = model.words.count > 0) {
                        Text(stringResource(if (mode == Destination.Combined) R.string.use_camera else R.string.use_reader))
                    }
                }
            }
            Spacer(Modifier.height(Space.md))
        }
    }
    if (library) LibraryDialog(model, { library = false }, start)
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.confirm_delete)) },
        confirmButton = {
            TextButton(onClick = { confirm = false; model.select(null, remove = true) }) {
                Text(stringResource(R.string.delete_script))
            }
        }, dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.cancel)) } })
}
