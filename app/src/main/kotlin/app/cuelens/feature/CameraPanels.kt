package app.cuelens.feature

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.cuelens.R
import app.cuelens.core.PermissionState
import app.cuelens.core.Space
import app.cuelens.domain.Access
import app.cuelens.domain.VideoMode
import app.cuelens.domain.VideoPolicy
import app.cuelens.engine.camera.*

@Composable
internal fun Grant(permission: PermissionState, label: Int) {
    val context = LocalContext.current
    var failed by remember { mutableStateOf(false) }
    val blocked = permission.access == Access.OpenSettings
    if (failed || blocked) Text(stringResource(R.string.permission_failed))
    Button(onClick = {
        try {
            if (blocked) context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)))
            else permission.requestAfterExplanation()
        } catch (_: ActivityNotFoundException) {
            failed = true
        } catch (_: SecurityException) {
            failed = true
        }
    }) { Text(stringResource(if (blocked) R.string.open_settings else label)) }
}

internal val VideoMode.summary: String
    get() = "${if (height == 2160) "4K" else "${height}p"} · $rate fps · ${codec.label}"

@Composable
internal fun CameraPanel(
    title: Int,
    dismiss: () -> Unit,
    busy: Boolean = false,
    body: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = { if (!busy) dismiss() }) {
        Surface(shape = MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxWidth().padding(Space.md)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleLarge)
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
                    .padding(vertical = Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm), content = body)
                TextButton(onClick = dismiss, enabled = !busy, modifier = Modifier.align(Alignment.End)) {
                    Text(stringResource(R.string.done))
                }
            }
        }
    }
}

@Composable
internal fun Options(
    ui: CameraUi,
    slow: Set<VideoMode>,
    seconds: Int,
    onSeconds: (Int) -> Unit,
    onMode: (VideoMode?) -> Unit,
) {
    Text(stringResource(R.string.countdown), style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
        listOf(0, 3, 5, 10).forEach { value ->
            FilterChip(selected = seconds == value, onClick = { onSeconds(value) },
                label = { Text(stringResource(R.string.seconds, value)) })
        }
    }
    HorizontalDivider()
    Text(stringResource(R.string.quality), style = MaterialTheme.typography.titleMedium)
    val modes = ui.lens?.modes.orEmpty().filterNot { it in ui.rejected }
    val best = VideoPolicy.automatic(modes - slow).firstOrNull()
    if (best != null) {
        Choice(ui.automatic && ui.mode != null, stringResource(R.string.highest), best.summary) { onMode(null) }
    }
    if (modes.isEmpty()) Text(stringResource(R.string.unsupported))
    modes.sortedByDescending { it.height }.forEach { mode ->
        val label = stringResource(if (mode.hardware) R.string.hardware else R.string.software)
        Choice(!ui.automatic && ui.mode == mode, mode.summary,
            "$label · ${mode.bitrate / 1_000_000f} Mbps") { onMode(mode) }
        if (mode in slow) Text(stringResource(R.string.slow_mode), color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun Choice(selected: Boolean, title: String, details: String, choose: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).selectable(selected, role = Role.RadioButton, onClick = choose),
        verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected, onClick = null)
        Column(Modifier.padding(start = Space.sm)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(details, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun Diagnostics(ui: CameraUi) {
    val catalog = ui.catalog
    if (catalog == null) {
        Text(stringResource(if (ui.issue == null) R.string.waiting else R.string.scan_error))
        return
    }
    if (catalog.incomplete) Text(stringResource(R.string.scan_error))
    Text(stringResource(R.string.session_info), style = MaterialTheme.typography.bodyMedium)
    Text(stringResource(R.string.encoders), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.encoder_note), style = MaterialTheme.typography.bodyMedium)
    for (encoder in catalog.encoders) {
        val type = stringResource(if (encoder.hardware) R.string.hardware else R.string.software)
        val preferred = if (encoder.preferred) " · " + stringResource(R.string.system_encoder) else ""
        Text("${encoder.codec.label} · $type$preferred\n${encoder.name}")
    }
    if (catalog.encoders.isEmpty()) Text(stringResource(R.string.unavailable))
    Text(stringResource(R.string.mic) + " · " +
        stringResource(if (catalog.audioAvailable) R.string.ready else R.string.unavailable))
    for (lens in catalog.lenses) {
        HorizontalDivider()
        val face = stringResource(if (lens.front) R.string.front else R.string.rear)
        Text("$face · ${lens.id}", style = MaterialTheme.typography.titleLarge)
        Text(stringResource(if (lens.canFocus) R.string.tap_focus else R.string.fixed_focus))
        Text(stringResource(R.string.streams), style = MaterialTheme.typography.titleMedium)
        Text(lens.sizes.joinToString())
        Text(stringResource(R.string.ae_rates), style = MaterialTheme.typography.titleMedium)
        Text(lens.rates.joinToString())
        Text(stringResource(R.string.checked_modes), style = MaterialTheme.typography.titleMedium)
        if (lens.modes.isEmpty()) Text(stringResource(R.string.unavailable))
        for (mode in lens.modes) {
            Text("${mode.summary} · ${mode.bitrate / 1_000_000f} Mbps\n${mode.encoder}")
            if (mode in ui.rejected) Text(stringResource(R.string.unavailable), color = MaterialTheme.colorScheme.error)
            else if (mode == ui.mode && ui.streaming) Text(stringResource(R.string.bound_mode),
                color = MaterialTheme.colorScheme.primary)
        }
    }
}

internal val CameraIssue.message: Int
    get() = when (this) {
        CameraIssue.NoLens -> R.string.no_lens
        CameraIssue.NoAuto -> R.string.no_auto
        CameraIssue.Inspection -> R.string.scan_error
        CameraIssue.Configuration -> R.string.unsupported
        CameraIssue.Hardware -> R.string.hardware_error
        CameraIssue.Busy -> R.string.busy_error
        CameraIssue.Disabled -> R.string.disabled_error
        CameraIssue.Focus -> R.string.focus_error
        CameraIssue.Zoom -> R.string.zoom_error
        CameraIssue.Fallback -> R.string.fallback
    }

internal val CaptureIssue.message: Int
    get() = when (this) {
        CaptureIssue.Permission -> R.string.permission_failed
        CaptureIssue.Storage -> R.string.read_space
        CaptureIssue.Space -> R.string.low_stop
        CaptureIssue.Heat -> R.string.heat_stop
        CaptureIssue.Battery -> R.string.battery_stop
        CaptureIssue.Audio -> R.string.audio_error
        CaptureIssue.Interrupted -> R.string.interrupted
        CaptureIssue.Encoder -> R.string.encoder_error
        CaptureIssue.Camera -> R.string.hardware_error
        CaptureIssue.Start -> R.string.start_error
        CaptureIssue.Stop -> R.string.stop_error
    }

internal val Publication.message: Int
    get() = when (this) {
        Publication.Saved -> R.string.saved_movie
        Publication.BelowTarget -> R.string.slow_movie
        Publication.UnexpectedFormat -> R.string.changed_movie
        Publication.MissingAudio -> R.string.no_audio_movie
        Publication.Empty -> R.string.empty_movie
        Publication.Unverified -> R.string.unverified_movie
        Publication.Pending -> R.string.pending_movie
    }
