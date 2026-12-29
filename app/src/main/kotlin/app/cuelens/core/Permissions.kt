package app.cuelens.core

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.cuelens.domain.Access
import app.cuelens.domain.accessFor

enum class DevicePermission(val permission: String) {
    Camera(Manifest.permission.CAMERA),
    Microphone(Manifest.permission.RECORD_AUDIO),
}

class PermissionState(val access: Access, val requestAfterExplanation: () -> Unit)

// A feature may call the callback only after the user accepts its rationale.
// Settings is read-only. A missing manifest declaration always prevents launch.
@Composable
fun Permissions.rememberPermission(item: DevicePermission): PermissionState {
    var denied by rememberSaveable(item) { mutableStateOf(false) }
    var access by remember(this, item) { mutableStateOf(status(item, denied)) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied = !granted
        access = status(item, denied)
    }
    LifecycleResumeEffect(item) {
        access = status(item, denied)
        if (access == Access.Granted) denied = false
        onPauseOrDispose { }
    }
    return PermissionState(access) {
        val current = status(item, denied)
        if (current == access && (current == Access.Explain || current == Access.ExplainAgain)) {
            request.launch(item.permission)
        } else {
            access = current
        }
    }
}

class Permissions(private val activity: Activity) {
    @Suppress("DEPRECATION") // The int overload also supports API 29–32.
    private val declared = activity.packageManager
        .getPackageInfo(activity.packageName, PackageManager.GET_PERMISSIONS)
        .requestedPermissions.orEmpty().toSet()

    fun status(item: DevicePermission, deniedInSession: Boolean = false): Access {
        val permission = item.permission
        return accessFor(
            declared = permission in declared,
            granted = activity.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED,
            showRationale = activity.shouldShowRequestPermissionRationale(permission),
            deniedInSession = deniedInSession,
        )
    }
}
