package app.cuelens

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import app.cuelens.core.AdaptivePage
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import app.cuelens.core.Motion
import app.cuelens.core.Permissions
import app.cuelens.feature.*

enum class Destination(val title: Int, val icon: Int) {
    Combined(R.string.combined, R.drawable.combined),
    Camera(R.string.camera, R.drawable.camera),
    Prompter(R.string.prompter, R.drawable.prompter),
    Scripts(R.string.scripts, R.drawable.scripts),
    Library(R.string.library, R.drawable.library),
    Pairing(R.string.pairing, R.drawable.pairing),
    Settings(R.string.settings, R.drawable.settings),
}

@Composable
fun CueApp(
    state: AppState,
    posture: Posture,
    permissions: Permissions,
    model: AppModel,
) {
    val nav = rememberNavController()
    val host = androidx.activity.compose.LocalActivity.current as MainActivity
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    LaunchedEffect(host.incoming.value, route) {
        if (route == "home" && host.incoming.value != null) nav.navigate(Destination.Scripts.name)
    }
    val back: () -> Unit = { nav.popBackStack("home", inclusive = false) }
    val navigate: (Destination) -> Unit = { target ->
        if (nav.currentDestination?.route == "home") {
            nav.navigate(target.name) { launchSingleTop = true }
        }
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column {
            if (route != Destination.Pairing.name) {
                if (route == Destination.Camera.name || route == Destination.Combined.name ||
                    route == Destination.Prompter.name || route == Destination.Scripts.name) {
                    app.cuelens.core.CueTheme(isDark = true) { StudioStrip(host.studio) }
                } else StudioStrip(host.studio)
            }
            NavHost(
                nav, startDestination = "home", modifier = Modifier.weight(1f),
                enterTransition = { fadeIn(tween(Motion.STANDARD)) },
                exitTransition = { fadeOut(tween(Motion.QUICK)) },
            ) {
                composable("home") {
                    AdaptivePage(posture.hinges, header = {
                        Brand { navigate(Destination.Settings) }
                        if (posture.failed) Text(stringResource(R.string.posture))
                        Errors(state.failures, model::retry)
                        if (state.recovered) Text(stringResource(R.string.recovered))
                    }, first = {
                        Group(R.string.modes) {
                            HomeRows(listOf(Destination.Combined, Destination.Camera, Destination.Prompter), navigate)
                        }
                    }, second = {
                        Group(R.string.workspace) {
                            HomeRows(listOf(Destination.Scripts, Destination.Library, Destination.Pairing), navigate)
                        }
                    })
                }
                Destination.entries.forEach { target ->
                    composable(target.name) {
                        if (target == Destination.Pairing) {
                            PairingScreen(host, permissions, posture, back) { next ->
                                nav.navigate(next.name) { launchSingleTop = true }
                            }
                        } else if (target == Destination.Camera) {
                            CameraScreen(permissions, posture, back)
                        } else if (target == Destination.Prompter || target == Destination.Combined || target == Destination.Scripts) {
                            PromptScreen(target, host.prompts, permissions, posture, back)
                        } else if (target == Destination.Settings) {
                            LifecycleResumeEffect(model) {
                                model.startDetails()
                                onPauseOrDispose { model.stopDetails() }
                            }
                            val owner = LocalLifecycleOwner.current
                            LaunchedEffect(owner) {
                                owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                                    while (true) {
                                        delay(15_000)
                                        model.refreshSpace()
                                    }
                                }
                            }
                            AdaptivePage(posture.hinges, header = {
                                Header(target, back)
                                Errors(state.failures, model::retry)
                                if (state.recovered) Text(stringResource(R.string.recovered))
                            }, first = {
                                AppearancePicker(state, model::select)
                            }, second = {
                                LocalDetails(state, permissions)
                                StorageCheck(state.check, model::checkDocument)
                            })
                        } else {
                            AdaptivePage(posture.hinges, header = { Header(target, back) }, first = {
                                Column {
                                    Text(stringResource(R.string.unavailable), style = MaterialTheme.typography.titleLarge)
                                    Text(stringResource(R.string.missing, stringResource(target.title)))
                                }
                            })
                        }
                    }
                }
            }
        }
    }
}
