package io.github.testertanim.pulsewave

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import dagger.hilt.android.AndroidEntryPoint
import io.github.testertanim.pulsewave.playback.PlaybackProblem
import io.github.testertanim.pulsewave.playback.PlayerController
import io.github.testertanim.pulsewave.ui.about.AboutScreen
import io.github.testertanim.pulsewave.ui.folders.FoldersRoute
import io.github.testertanim.pulsewave.ui.library.LibraryRoute
import io.github.testertanim.pulsewave.ui.library.LibraryViewModel
import io.github.testertanim.pulsewave.ui.player.NowPlayingScreen
import io.github.testertanim.pulsewave.ui.theme.PulseWaveTheme
import javax.inject.Inject

private object Routes {
    const val LIBRARY = "library"
    const val NOW_PLAYING = "now_playing"
    const val FOLDERS = "folders"
    const val ABOUT = "about"
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var player: PlayerController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PulseWaveTheme { PulseWaveNavigation(player) }
        }
    }

    override fun onStart() {
        super.onStart()
        player.connect()
    }

    override fun onStop() {
        // A rotation stops and restarts the activity; keep the connection through it.
        if (!isChangingConfigurations) player.disconnect()
        super.onStop()
    }
}

@Composable
private fun PulseWaveNavigation(player: PlayerController) {
    val navController = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    ReportPlaybackProblems(player, snackbar)

    NavHost(navController, startDestination = Routes.LIBRARY) {
        composable(Routes.LIBRARY) {
            LibraryRoute(
                viewModel = hiltViewModel<LibraryViewModel>(),
                player = player,
                snackbar = snackbar,
                onOpenNowPlaying = {
                    navController.navigate(Routes.NOW_PLAYING) { launchSingleTop = true }
                },
                onOpenFolders = {
                    navController.navigate(Routes.FOLDERS) { launchSingleTop = true }
                },
                onOpenAbout = {
                    navController.navigate(Routes.ABOUT) { launchSingleTop = true }
                },
            )
        }
        composable(Routes.NOW_PLAYING) {
            NowPlayingScreen(player, snackbar, onBack = { navController.navigateUp() })
        }
        composable(Routes.FOLDERS) {
            FoldersRoute(hiltViewModel(), snackbar, onBack = { navController.navigateUp() })
        }
        composable(Routes.ABOUT) {
            AboutScreen(onBack = { navController.navigateUp() })
        }
    }
}

@Composable
private fun ReportPlaybackProblems(player: PlayerController, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(player, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            player.problems.collect { problem ->
                val message = when (problem) {
                    is PlaybackProblem.Skipped ->
                        context.getString(R.string.problem_skipped, problem.title)
                    is PlaybackProblem.Stopped ->
                        context.getString(R.string.problem_stopped, problem.title)
                    PlaybackProblem.NotConnected -> context.getString(R.string.problem_no_player)
                }
                snackbar.showSnackbar(message)
            }
        }
    }
}
