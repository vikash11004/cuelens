package app.cuelens.feature

import android.Manifest
import android.content.Intent
import androidx.core.net.toUri
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.cuelens.*
import app.cuelens.R
import app.cuelens.connectivity.*
import app.cuelens.core.*
import app.cuelens.domain.*

private fun String.displayPin() = chunked(4).joinToString(" ")

private val Phase.label get() = when (this) {
    Phase.Off -> R.string.studio_title
    Phase.Hosting -> R.string.hosting
    Phase.Looking -> R.string.looking
    Phase.Connecting -> R.string.linking
    Phase.Approval -> R.string.waiting_approval
    Phase.Online -> R.string.paired_now
    Phase.Retrying -> R.string.retry_link
    Phase.Paused -> R.string.paused_link
    Phase.Failed -> R.string.failed_link
}

private val Problem.label get() = when (this) {
    Problem.Network -> R.string.link_lost
    Problem.Identity -> R.string.pin_failed
    Problem.Refused -> R.string.refused
    Problem.Protocol -> R.string.bad_protocol
    Problem.Storage -> R.string.identity_error
    Problem.Expired -> R.string.expired_link
    Problem.Ended -> R.string.session_ended
}

@Composable
internal fun StudioStrip(model: StudioModel) {
    val state by model.state.collectAsStateWithLifecycle()
    val role = state.role ?: return
    val control by model.control.state.collectAsStateWithLifecycle()
    val mounted by model.control.mounted.collectAsStateWithLifecycle()
    var confirm by remember(state.peer, mounted, state.phase) { mutableStateOf(false) }
    val alert = state.phase != Phase.Online
    if (confirm && mounted && !alert) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.allow_control)) },
        text = { Column { Text(stringResource(R.string.allow_detail)); state.peer?.let { Fingerprint(it) } } },
        confirmButton = { Button(onClick = { model.control.arm(); confirm = false }) {
            Text(stringResource(R.string.approve))
        } }, dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.cancel)) } })
    Surface(color = if (alert) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            val name = stringResource(if (role == StudioRole.Camera) R.string.camera_short else R.string.reader_short)
            val status = when {
                alert -> state.phase.label
                role == StudioRole.Camera && control.armed -> R.string.control_active
                state.recording -> R.string.status_rec
                state.incoming != null && !alert -> R.string.pending_sync
                else -> state.phase.label
            }
            Text("$name · " + stringResource(status), Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (mounted && role == StudioRole.Camera && (control.armed || !alert && control.available)) {
                TextButton(onClick = { if (control.armed) model.control.disarm() else confirm = true }) {
                    Text(stringResource(if (control.armed) R.string.lock_camera else R.string.allow_control))
                }
            }
            TextButton(onClick = { model.disconnect() }) { Text(stringResource(R.string.disconnect)) }
        }
    }
}

@Composable
internal fun PairingScreen(host: MainActivity, permissions: Permissions, posture: Posture,
    back: () -> Unit, open: (Destination) -> Unit) {
    val model = host.studio
    val state by model.state.collectAsStateWithLifecycle()
    val prompts = host.prompts
    var help by remember { mutableStateOf(false) }
    var forget by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }
    fun granted() = Build.VERSION.SDK_INT < 37 ||
        host.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == android.content.pm.PackageManager.PERMISSION_GRANTED
    var allowed by remember { mutableStateOf(granted()) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = it
        denied = !it
    }
    LifecycleResumeEffect(model) {
        allowed = granted()
        if (!allowed && model.state.value.role != null) model.disconnect()
        onPauseOrDispose {}
    }
    LaunchedEffect(model) { model.prepare() }
    LaunchedEffect(state.peer) { if (state.peer != null) prompts.open() }
    // Don't expose an invitation in screenshots or the recents thumbnail.
    DisposableEffect(host) {
        val flag = WindowManager.LayoutParams.FLAG_SECURE
        val keep = host.window.attributes.flags and flag != 0
        host.window.addFlags(flag)
        onDispose { if (!keep) host.window.clearFlags(flag) }
    }
    AdaptivePage(posture.hinges, header = { Header(Destination.Pairing, back) }, first = {
        Column(Modifier.fillMaxWidth().imePadding().glass().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.role == null) {
                Text(stringResource(R.string.studio_title), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.studio_intro))
                if (!allowed) {
                    Text(stringResource(R.string.studio_permission))
                    Button(onClick = { if (Build.VERSION.SDK_INT >= 37) request.launch(Manifest.permission.ACCESS_LOCAL_NETWORK) }) {
                        Text(stringResource(R.string.allow_lan))
                    }
                    if (denied) TextButton(onClick = {
                        host.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, ("package:" + host.packageName).toUri()))
                    }) { Text(stringResource(R.string.network_options)) }
                }
                for (role in StudioRole.entries) {
                    val camera = role == StudioRole.Camera
                    Card(onClick = { model.choose(role) }, enabled = allowed && state.pin.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (camera) ModeSymbol(R.drawable.camera, Color(0xFF57BDFF), Color(0xFF1550F9))
                            else ModeSymbol(R.drawable.prompter, Color(0xFFBB87FF), Color(0xFF6832E6))
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(stringResource(if (camera) R.string.camera_role else R.string.reader_role),
                                    style = MaterialTheme.typography.titleMedium)
                                Text(stringResource(if (camera) R.string.camera_help else R.string.reader_help),
                                    style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                Text(stringResource(R.string.link_only))
            } else {
                Text(stringResource(if (state.role == StudioRole.Camera) R.string.camera_role else R.string.reader_role),
                    style = MaterialTheme.typography.titleLarge)
                Text(stringResource(state.phase.label), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                if (state.recording) Text(stringResource(R.string.status_rec))
                state.delayMs?.let { ms ->
                    Text(stringResource(when {
                        ms < 100 -> R.string.link_fast
                        ms < 300 -> R.string.link_fair
                        else -> R.string.link_slow
                    }, ms))
                }
                OutlinedButton(onClick = { model.disconnect() }) { Text(stringResource(R.string.disconnect)) }
            }
            state.problem?.let { Text(stringResource(it.label), color = MaterialTheme.colorScheme.error) }
            if (state.problem == Problem.Storage && state.role == null) {
                Button(onClick = { model.prepare() }) { Text(stringResource(R.string.retry)) }
            }
            if (state.discoveryWarning) Text(stringResource(R.string.nsd_failure))
            if (state.role != null && state.peer == null && state.phase != Phase.Failed) {
                if (state.role == StudioRole.Camera) CameraInvite(model, state)
                else ReaderJoin(model, state, permissions)
            }
            if (state.peer != null) {
                if (state.role == StudioRole.Reader) RemoteBar(model, prompts)
                Connected(model, state, prompts, open)
            }
        }
    }, second = {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            HorizontalDivider()
            Text(stringResource(R.string.identity_short), style = MaterialTheme.typography.titleMedium)
            if (state.pin.isNotEmpty()) Fingerprint(state.pin)
            state.knownCamera?.let { Text(stringResource(R.string.camera_known, it.displayPin())) }
            state.knownReader?.let { Text(stringResource(R.string.reader_known, it.displayPin())) }
            if (state.knownReader != null || state.knownCamera != null) {
                TextButton(onClick = { forget = true }) { Text(stringResource(R.string.revoke)) }
            }
            TextButton(onClick = { help = true }) { Text(stringResource(R.string.help_title)) }
        }
    })
    if (help) CameraPanel(R.string.help_title, { help = false }) { Text(stringResource(R.string.help_text)) }
    if (forget) AlertDialog(onDismissRequest = { forget = false }, title = { Text(stringResource(R.string.revoke)) },
        text = { Text(stringResource(R.string.revoke_detail)) },
        confirmButton = { TextButton(onClick = { forget = false; model.revoke() }) { Text(stringResource(R.string.revoke)) } },
        dismissButton = { TextButton(onClick = { forget = false }) { Text(stringResource(R.string.cancel)) } })
    state.candidate?.let { pin ->
        AlertDialog(onDismissRequest = { model.approve(pin, false) },
            title = { Text(stringResource(R.string.approval_question)) },
            text = { Column { Text(stringResource(R.string.approval_hint)); Fingerprint(pin) } },
            confirmButton = { Button(onClick = { model.approve(pin, true) }) { Text(stringResource(R.string.approve)) } },
            dismissButton = { TextButton(onClick = { model.approve(pin, false) }) { Text(stringResource(R.string.deny)) } })
    }
}

@Composable
private fun Fingerprint(pin: String) {
    Text(pin.displayPin(), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun CameraInvite(model: StudioModel, state: StudioState) {
    var selected by remember { mutableStateOf("") }
    val ip = selected.takeIf { it in state.addresses } ?: state.addresses.firstOrNull()
    if (ip == null || state.port == 0) Text(stringResource(R.string.no_address))
    else {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            state.addresses.forEach { address ->
                FilterChip(address == ip, { selected = address }, { Text("$address:${state.port}") })
            }
        }
        state.code?.let { code ->
            val invitation = Invitation(LocalEndpoint(ip, state.port), state.pin, code)
            Text(stringResource(R.string.invite_guide))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { InvitationImage(invitation) }
            Text(stringResource(R.string.code_label) + " · " + code.chunked(5).joinToString(" "),
                style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.time_left, state.seconds))
            Text(stringResource(R.string.fingerprint_label))
            Fingerprint(state.pin)
        }
    }
    if (state.code == null && state.candidate == null) {
        Button(onClick = { model.choose(StudioRole.Camera) }) { Text(stringResource(R.string.new_code)) }
    }
}

@Composable
private fun ReaderJoin(model: StudioModel, state: StudioState, permissions: Permissions) {
    if (state.phase != Phase.Looking) {
        Text(stringResource(R.string.my_identity, state.pin.displayPin()))
        return
    }
    var scanning by remember { mutableStateOf(false) }
    var ip by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    val code = remember { TextFieldState() }
    var manual by remember { mutableStateOf(false) }
    var invalid by remember { mutableStateOf(false) }
    if (scanning) {
        val camera = permissions.rememberPermission(DevicePermission.Camera)
        if (camera.access == Access.Granted) ScanCamera {
            ip = it.endpoint.ip
            port = it.endpoint.port.toString()
            pin = it.pin
            code.setTextAndPlaceCursorAtEnd(it.code)
            scanning = false
            manual = true
            invalid = false
        } else {
            Text(stringResource(R.string.scan_help))
            Grant(camera, R.string.grant_camera)
        }
        TextButton(onClick = { scanning = false }) { Text(stringResource(R.string.scan_cancel)) }
        return
    }
    Button(onClick = { scanning = true }) { Text(stringResource(R.string.scan_qr)) }
    if (state.nearby.isNotEmpty()) Text(stringResource(R.string.nearby_cameras))
    for (nearby in state.nearby) {
        OutlinedButton(onClick = {
            ip = nearby.endpoint.ip
            port = nearby.endpoint.port.toString()
            code.setTextAndPlaceCursorAtEnd("")
            pin = state.knownCamera?.takeIf { nearby.name.startsWith("CueLens-" + it.take(12)) }.orEmpty()
            manual = true
        }) { Text("${nearby.name} · ${nearby.endpoint}") }
    }
    if (!manual) TextButton(onClick = { manual = true }) { Text(stringResource(R.string.manual_pair)) }
    else {
        Text(stringResource(R.string.verify_camera))
        OutlinedTextField(ip, { ip = it.trim().take(15) }, label = { Text(stringResource(R.string.ip_label)) },
            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        OutlinedTextField(port, { port = it.take(5) }, label = { Text(stringResource(R.string.port_label)) },
            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        if (state.knownCamera != null) TextButton(onClick = { pin = state.knownCamera; code.setTextAndPlaceCursorAtEnd("") }) {
            Text(stringResource(R.string.use_known))
        }
        OutlinedTextField(pin, { pin = it.replace(" ", "").uppercase().take(32) },
            label = { Text(stringResource(R.string.fingerprint_label)) })
        OutlinedSecureTextField(state = code, label = { Text(stringResource(R.string.code_label)) },
            inputTransformation = { if (length > 11) revertAllChanges() },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
        if (invalid) Text(stringResource(R.string.invalid_code), color = MaterialTheme.colorScheme.error)
        Button(onClick = {
            try {
                val token = code.text.toString().replace(" ", "")
                require(pin == state.knownCamera || token.isNotEmpty())
                model.connect(Invitation(LocalEndpoint(ip, port.toInt()), pin, token))
            } catch (_: IllegalArgumentException) { invalid = true }
        }) { Text(stringResource(R.string.join)) }
    }
}

@Composable
private fun Connected(model: StudioModel, state: StudioState, prompts: PromptModel, open: (Destination) -> Unit) {
    val camera = state.role == StudioRole.Camera
    Text(stringResource(R.string.peer_label, state.peer!!.displayPin()))
    Text(stringResource(R.string.connection_note))
    Button(onClick = { open(if (camera) Destination.Camera else Destination.Prompter) }) {
        Text(stringResource(if (camera) R.string.open_local_camera else R.string.open_local_reader))
    }
    if (camera && prompts.words.count > 0) OutlinedButton(onClick = { open(Destination.Combined) }) {
        Text(stringResource(R.string.use_camera))
    }
    HorizontalDivider()
    if (prompts.failed) TextButton(onClick = prompts::retry) { Text(stringResource(R.string.reader_failed)) }
    if (prompts.loaded && !prompts.loading) {
        val script = prompts.script
        Text(stringResource(R.string.sync_explain))
        if (script.content.isNotBlank()) Text(script.title.ifBlank { stringResource(R.string.untitled_script) },
            style = MaterialTheme.typography.titleMedium)
        OutlinedButton(onClick = { open(Destination.Scripts) }) { Text(stringResource(R.string.choose_script)) }
        Button(onClick = {
            model.send(Snapshot(script.title, script.content, script.organization.chapters, prompts.style))
        }, enabled = script.content.isNotBlank() && state.phase == Phase.Online && state.delivery != Delivery.Sending) {
            Text(stringResource(R.string.sync_send))
        }
        if (state.delivery != Delivery.None) Text(stringResource(
            if (state.delivery == Delivery.Delivered) R.string.sent_link else R.string.sending_link))
        state.incoming?.let { snapshot ->
            if (state.waiting.isNotEmpty()) Text("1 / ${state.waiting.size + 1}")
            Text(stringResource(R.string.incoming_link, snapshot.title.ifBlank { stringResource(R.string.untitled_script) }))
            Button(onClick = { prompts.receive(snapshot) { model.dismiss(snapshot) } }) { Text(stringResource(R.string.save_link)) }
            TextButton(onClick = { model.dismiss(snapshot) }) { Text(stringResource(R.string.discard_link)) }
        }
    }
}
