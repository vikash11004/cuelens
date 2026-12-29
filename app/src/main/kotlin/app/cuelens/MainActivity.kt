package app.cuelens

import android.graphics.Rect
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import app.cuelens.core.CueTheme
import app.cuelens.core.DeviceDiagnostics
import app.cuelens.core.Permissions
import app.cuelens.core.isDark
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

data class Posture(val hinges: List<Rect> = emptyList(), val failed: Boolean = false)

class MainActivity : ComponentActivity() {
    internal var readerKey: ((android.view.KeyEvent) -> Boolean)? = null
    internal var readerLight: (() -> Unit)? = null
    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean =
        readerKey?.invoke(event) == true || super.onKeyDown(keyCode, event)

    override fun onKeyUp(keyCode: Int, event: android.view.KeyEvent): Boolean =
        readerKey?.invoke(event) == true || super.onKeyUp(keyCode, event)

    internal val prompts by viewModels<PromptModel> { (application as CueLens).modelFactory }
    private val studioDelegate = viewModels<app.cuelens.connectivity.StudioModel> { (application as CueLens).modelFactory }
    internal val studio by studioDelegate

    override fun onStart() {
        super.onStart()
        if (studioDelegate.isInitialized()) studio.foreground()
    }

    override fun onStop() {
        if (!isChangingConfigurations && studioDelegate.isInitialized()) studio.background()
        super.onStop()
    }
    private val model by viewModels<AppModel> { (application as CueLens).modelFactory }

    internal val incoming = androidx.compose.runtime.mutableStateOf<android.content.Intent?>(null)
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        if (intent.action == android.content.Intent.ACTION_SEND) incoming.value = intent
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null && intent.action == android.content.Intent.ACTION_SEND) incoming.value = intent
        enableEdgeToEdge()
        setContent {
            val state by model.state.collectAsStateWithLifecycle()
            val dark = state.appearance.isDark()
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            val windows = remember {
                WindowInfoTracker.getOrCreate(this).windowLayoutInfo(this).map { layout ->
                    val folds = layout.displayFeatures.filterIsInstance<FoldingFeature>()
                        .filter { it.isSeparating }.map { it.bounds }
                    Posture(folds)
                }.catch {
                    if (it !is Exception || it is kotlinx.coroutines.CancellationException) throw it
                    DeviceDiagnostics.postureUnavailable()
                    emit(Posture(failed = true))
                }
            }
            val posture by windows.collectAsStateWithLifecycle(Posture())
            val permissions = remember { Permissions(this) }
            CueTheme(dark) {
                if (state.themeReady) CueApp(state, posture, permissions, model)
            }
        }
    }
}
