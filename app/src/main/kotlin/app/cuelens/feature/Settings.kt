package app.cuelens.feature

import android.net.Uri
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.cuelens.Check
import android.text.format.Formatter
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.painterResource
import app.cuelens.AppState
import app.cuelens.R
import app.cuelens.core.DevicePermission
import app.cuelens.core.Failure
import app.cuelens.core.Permissions
import app.cuelens.core.Space
import app.cuelens.core.rememberPermission
import app.cuelens.domain.Access
import app.cuelens.domain.Appearance

@Composable
fun AppearancePicker(state: AppState, select: (Appearance) -> Unit) {
    Group(R.string.appearance) {
        Column(Modifier.selectableGroup()) {
            Appearance.entries.forEach { item ->
                val title = when (item) {
                    Appearance.System -> R.string.system
                    Appearance.Light -> R.string.light
                    Appearance.Dark -> R.string.dark
                }
                if (item != Appearance.entries.first()) HorizontalDivider(Modifier.padding(start = 16.dp), thickness = .5.dp)
                val chosen = state.appearance == item
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp)
                        .selectable(chosen, enabled = !state.saving, role = Role.RadioButton) { select(item) }
                        .padding(horizontal = Space.md, vertical = Space.sm),
                    horizontalArrangement = Arrangement.spacedBy(Space.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(title), Modifier.weight(1f))
                    if (chosen) Icon(painterResource(R.drawable.tick), null, tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
fun ColumnScope.LocalDetails(state: AppState, permissions: Permissions) {
    val context = LocalContext.current
    val unknown = stringResource(R.string.unavailable)
    val loading = stringResource(R.string.waiting)
    Group(R.string.local) {
        Detail(R.string.count, if (Failure.ReadDatabase in state.failures) unknown else state.scriptCount?.toString() ?: loading)
        Detail(R.string.space, if (Failure.ReadSpace in state.failures) unknown else
            state.freeBytes?.let { Formatter.formatFileSize(context, it) } ?: loading)
    }
    Group(R.string.access) {
        DevicePermission.entries.forEach { permission ->
            val status = permissions.rememberPermission(permission).access
            val label = when (permission) {
                DevicePermission.Camera -> R.string.lens
                DevicePermission.Microphone -> R.string.mic
            }
            val value = when (status) {
                Access.Undeclared -> R.string.unused
                Access.Granted -> R.string.allowed
                else -> R.string.denied
            }
            Detail(label, stringResource(value))
        }
    }
}

@Composable
private fun Detail(title: Int, value: String) {
    Row(Modifier.fillMaxWidth().padding(Space.md), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        Text(stringResource(title), Modifier.weight(1f))
        Text(value, Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun StorageCheck(check: Check, verify: (Uri) -> Unit) {
    var pickerFailed by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val uri = result.data?.data
            if (uri?.scheme == "content") verify(uri) else pickerFailed = true
        }
    }
    Group(R.string.storage_check) {
        Column(Modifier.padding(Space.md), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Text(stringResource(R.string.check_explain), style = MaterialTheme.typography.bodyMedium)
            val message = if (pickerFailed) R.string.check_failed else when (check) {
                Check.Idle -> null
                Check.Running -> R.string.waiting
                Check.Passed -> R.string.check_passed
                Check.Invalid -> R.string.check_invalid
                Check.LowStorage -> R.string.check_space
                Check.Failed -> R.string.check_failed
                Check.CleanupFailed -> R.string.check_cleanup
            }
            if (message != null) Text(stringResource(message), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            OutlinedButton(enabled = check != Check.Running, onClick = {
                pickerFailed = false
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "text/plain"
                    putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                }
                try {
                    picker.launch(intent)
                } catch (_: android.content.ActivityNotFoundException) {
                    pickerFailed = true
                } catch (_: SecurityException) {
                    pickerFailed = true
                }
            }) { Text(stringResource(R.string.choose_text)) }
        }
    }
}

@Composable
fun Errors(failures: Set<Failure>, retry: (Failure) -> Unit) {
    failures.forEach { failure ->
        val message = when (failure) {
            Failure.ReadPreferences -> R.string.read_preferences
            Failure.SavePreferences -> R.string.save_preferences
            Failure.ReadDatabase -> R.string.read_database
            Failure.ReadSpace -> R.string.read_space
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(message), Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { retry(failure) }) { Text(stringResource(R.string.retry)) }
        }
    }
}
