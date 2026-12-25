package io.github.testertanim.pulsewave.ui.library

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.testertanim.pulsewave.R
import io.github.testertanim.pulsewave.playback.PlayerController
import io.github.testertanim.pulsewave.source.local.audioPermission

private fun canReadMusic(context: Context) =
    context.checkSelfPermission(audioPermission) == PackageManager.PERMISSION_GRANTED

/** Connects the library screen to the permission, the songs and the player. */
@Composable
fun LibraryRoute(
    viewModel: LibraryViewModel,
    player: PlayerController,
    snackbar: SnackbarHostState,
    onOpenNowPlaying: () -> Unit,
    onOpenFolders: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val playerState by player.state.collectAsStateWithLifecycle()

    var granted by remember { mutableStateOf(canReadMusic(context)) }
    // Android stops showing the dialog after repeated refusals. Only Settings helps then.
    var blocked by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        blocked = !it && activity?.shouldShowRequestPermissionRationale(audioPermission) == false
        if (it) viewModel.load()
    }

    // Also picks up a permission given in Settings and files added while away.
    LifecycleResumeEffect(Unit) {
        granted = canReadMusic(context)
        if (granted) viewModel.load()
        onPauseOrDispose {}
    }

    if ((state as? LibraryState.Ready)?.scanFailed == true) {
        val message = stringResource(R.string.library_scan_failed)
        LaunchedEffect(message) { snackbar.showSnackbar(message) }
    }

    val access = when {
        granted -> Access.Granted
        blocked -> Access.Blocked
        else -> Access.Needed
    }

    LibraryScreen(
        access = access,
        state = state,
        playerState = playerState,
        snackbar = snackbar,
        onAllowAccess = { request.launch(audioPermission) },
        onOpenSettings = {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null),
                ),
            )
        },
        onRetry = viewModel::load,
        onPlay = { songs, index -> player.play(songs, index) },
        onTogglePlayPause = player::togglePlayPause,
        onNext = player::next,
        onOpenNowPlaying = onOpenNowPlaying,
        onOpenFolders = onOpenFolders,
        onOpenAbout = onOpenAbout,
    )
}
