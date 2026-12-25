package io.github.testertanim.pulsewave.ui.library

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.testertanim.pulsewave.source.local.audioPermission

enum class Access { Granted, Needed, Blocked }

/** Whether the music can be read, and the two ways of getting permission. */
class MusicAccess(
    val access: Access,
    val request: () -> Unit,
    val openSettings: () -> Unit,
)

private fun canReadMusic(context: Context) =
    context.checkSelfPermission(audioPermission) == PackageManager.PERMISSION_GRANTED

/** [onAvailable] runs whenever the app comes to the front and the music can be read. */
@Composable
fun rememberMusicAccess(onAvailable: () -> Unit): MusicAccess {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var granted by remember { mutableStateOf(canReadMusic(context)) }
    // Android stops showing the dialog after repeated refusals. Only Settings helps then.
    var blocked by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        blocked = !it && activity?.shouldShowRequestPermissionRationale(audioPermission) == false
        if (it) onAvailable()
    }

    // Also picks up a permission given in Settings and files added while away.
    LifecycleResumeEffect(Unit) {
        granted = canReadMusic(context)
        if (granted) onAvailable()
        onPauseOrDispose {}
    }

    return MusicAccess(
        access = when {
            granted -> Access.Granted
            blocked -> Access.Blocked
            else -> Access.Needed
        },
        request = { request.launch(audioPermission) },
        openSettings = {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null),
                ),
            )
        },
    )
}
