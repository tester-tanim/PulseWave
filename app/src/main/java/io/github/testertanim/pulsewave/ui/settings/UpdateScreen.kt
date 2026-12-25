package io.github.testertanim.pulsewave.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.testertanim.pulsewave.R
import io.github.testertanim.pulsewave.update.UpdateProblem
import java.io.File
import kotlinx.coroutines.launch

private const val APK_TYPE = "application/vnd.android.package-archive"

@Composable
fun UpdateScreen(
    state: UpdateState,
    currentVersion: String,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cannotOpen = stringResource(R.string.settings_cannot_open)
    var allowed by remember { mutableStateOf(true) }
    // Read again on return from the system's settings.
    LifecycleResumeEffect(context) {
        allowed = context.packageManager.canRequestPackageInstalls()
        onPauseOrDispose {}
    }

    Page(stringResource(R.string.update_title), onBack, snackbar) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(R.string.update_current, currentVersion))
            when (state) {
                UpdateState.Idle -> Button(onClick = onCheck) {
                    Text(stringResource(R.string.update_check))
                }
                UpdateState.Checking -> {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.update_checking))
                }
                UpdateState.UpToDate -> {
                    Text(stringResource(R.string.update_none))
                    Button(onClick = onCheck) { Text(stringResource(R.string.update_check_again)) }
                }
                is UpdateState.Available -> {
                    Text(
                        stringResource(R.string.update_available, state.release.version.toString()),
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center,
                    )
                    if (state.release.notes.isNotEmpty()) {
                        Text(state.release.notes, Modifier.fillMaxWidth())
                    }
                    Button(onClick = onDownload) {
                        Text(
                            stringResource(
                                R.string.update_download,
                                Formatter.formatShortFileSize(context, state.release.sizeBytes),
                            ),
                        )
                    }
                }
                is UpdateState.Downloading -> {
                    Text(
                        stringResource(
                            R.string.update_downloading,
                            state.release.version.toString(),
                        ),
                    )
                    LinearProgressIndicator(
                        progress = { state.progress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                is UpdateState.Downloaded -> {
                    Text(stringResource(R.string.update_checked), textAlign = TextAlign.Center)
                    if (!allowed) {
                        Text(stringResource(R.string.update_allow), textAlign = TextAlign.Center)
                    }
                    Button(
                        onClick = {
                            val intent =
                                if (allowed) installIntent(context, state.file) else allowIntent(context)
                            if (!context.tryToStart(intent)) {
                                scope.launch { snackbar.showSnackbar(cannotOpen) }
                            }
                        },
                    ) {
                        Text(
                            stringResource(
                                if (allowed) R.string.update_install else R.string.update_allow_button,
                            ),
                        )
                    }
                }
                is UpdateState.Failed -> {
                    Text(stringResource(state.problem.message()), textAlign = TextAlign.Center)
                    if (state.release != null) {
                        Button(onClick = onDownload) {
                            Text(stringResource(R.string.update_download_again))
                        }
                    } else {
                        Button(onClick = onCheck) {
                            Text(stringResource(R.string.update_check_again))
                        }
                    }
                }
            }
        }
    }
}

private fun UpdateProblem.message() = when (this) {
    UpdateProblem.Network -> R.string.update_problem_network
    UpdateProblem.Server -> R.string.update_problem_server
    UpdateProblem.BadRelease -> R.string.update_problem_release
    UpdateProblem.Damaged -> R.string.update_problem_damaged
    UpdateProblem.NotOurs -> R.string.update_problem_not_ours
    UpdateProblem.NotNewer -> R.string.update_problem_not_newer
    UpdateProblem.Storage -> R.string.update_problem_storage
}

/** Hands the file to Android's installer, which asks before doing anything. */
private fun installIntent(context: Context, apk: File): Intent = Intent(Intent.ACTION_VIEW)
    .setDataAndType(
        FileProvider.getUriForFile(context, "${context.packageName}.updates", apk),
        APK_TYPE,
    )
    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

/** Android's switch for letting this app install apps. */
private fun allowIntent(context: Context) = Intent(
    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
    Uri.fromParts("package", context.packageName, null),
)
