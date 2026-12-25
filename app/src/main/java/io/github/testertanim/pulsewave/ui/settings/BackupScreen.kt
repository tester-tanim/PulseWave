package io.github.testertanim.pulsewave.ui.settings

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.testertanim.pulsewave.R
import java.time.LocalDate
import kotlinx.coroutines.launch

@Composable
fun BackupScreen(
    stage: BackupStage,
    snackbar: SnackbarHostState,
    onSave: (Uri) -> Unit,
    onRestore: (Uri) -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val cannotOpen = stringResource(R.string.settings_cannot_open)
    val chooseTarget = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { it?.let(onSave) }
    val chooseBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { it?.let(onRestore) }

    fun open(launch: () -> Unit) {
        try {
            launch()
        } catch (error: ActivityNotFoundException) {
            scope.launch { snackbar.showSnackbar(cannotOpen) }
        }
    }

    Page(stringResource(R.string.backup_title), onBack, snackbar) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val working = stage == BackupStage.Working
            Text(stringResource(R.string.backup_explanation))
            Button(
                onClick = { open { chooseTarget.launch("pulsewave-${LocalDate.now()}.json") } },
                enabled = !working,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.backup_save)) }

            Text(stringResource(R.string.backup_restore_explanation))
            OutlinedButton(
                // File managers disagree about the type of such a file, so all are offered.
                onClick = { open { chooseBackup.launch(arrayOf("*/*")) } },
                enabled = !working,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.backup_restore)) }

            if (working) LinearProgressIndicator(Modifier.fillMaxWidth())
            stage.words()?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
    }
}

@Composable
private fun BackupStage.words(): String? = when (this) {
    BackupStage.Idle -> null
    BackupStage.Working -> stringResource(R.string.backup_working)
    BackupStage.Saved -> stringResource(R.string.backup_saved)
    is BackupStage.Restored -> stringResource(R.string.backup_restored) + if (missing > 0) {
        " " + pluralStringResource(R.plurals.backup_missing, missing, missing)
    } else {
        ""
    }
    BackupStage.SaveFailed -> stringResource(R.string.backup_save_failed)
    BackupStage.RestoreFailed -> stringResource(R.string.backup_restore_failed)
    BackupStage.NotOurs -> stringResource(R.string.backup_not_ours)
    BackupStage.TooNew -> stringResource(R.string.backup_too_new)
}
