package io.github.testertanim.pulsewave.ui.settings

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.github.testertanim.pulsewave.R
import io.github.testertanim.pulsewave.crash.CrashReport
import io.github.testertanim.pulsewave.ui.common.Content
import io.github.testertanim.pulsewave.ui.common.Message
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch

/** More than this is cut off when shared, which keeps within what Android can pass on. */
private const val SHARED_CHARACTERS = 50_000

@Composable
fun CrashScreen(
    reports: Content<List<CrashReport>>,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onClear: () -> Unit,
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    val list = (reports as? Content.Ready)?.value

    Page(
        title = stringResource(R.string.crash_title),
        onBack = onBack,
        snackbar = snackbar,
        actions = {
            if (!list.isNullOrEmpty()) {
                TextButton(onClick = { confirming = true }) {
                    Text(stringResource(R.string.crash_delete_all))
                }
            }
        },
    ) { padding ->
        val space = Modifier
            .fillMaxSize()
            .padding(padding)
        when {
            reports == Content.Failed -> Message(
                stringResource(R.string.crash_read_failed),
                space,
                action = stringResource(R.string.try_again),
                onAction = onRetry,
            )
            list == null -> Box(space, contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            list.isEmpty() -> Message(stringResource(R.string.crash_none), space)
            else -> Reports(list, snackbar, space)
        }
    }

    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.crash_delete_all)) },
            text = { Text(stringResource(R.string.crash_delete_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClear()
                        confirming = false
                    },
                ) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun Reports(
    reports: List<CrashReport>,
    snackbar: SnackbarHostState,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cannotShare = stringResource(R.string.settings_cannot_open)
    var open by remember { mutableStateOf<Long?>(null) }
    val dates = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }

    LazyColumn(modifier) {
        item {
            Text(
                stringResource(R.string.crash_privacy),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
        items(reports, key = { it.timeMs }) { report ->
            Column(Modifier.fillMaxWidth()) {
                ListItem(
                    headlineContent = { Text(dates.format(Date(report.timeMs))) },
                    // The line that names what went wrong follows the empty one.
                    supportingContent = {
                        Text(report.text.substringAfter("\n\n").substringBefore('\n'), maxLines = 2)
                    },
                    modifier = Modifier.clickable {
                        open = if (open == report.timeMs) null else report.timeMs
                    },
                )
                if (open == report.timeMs) {
                    Text(
                        report.text,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        softWrap = false,
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(16.dp),
                    )
                    TextButton(
                        onClick = {
                            val send = Intent(Intent.ACTION_SEND)
                                .setType("text/plain")
                                .putExtra(Intent.EXTRA_TEXT, report.text.take(SHARED_CHARACTERS))
                            if (!context.tryToStart(Intent.createChooser(send, null))) {
                                scope.launch { snackbar.showSnackbar(cannotShare) }
                            }
                        },
                        modifier = Modifier.padding(horizontal = 8.dp),
                    ) {
                        Text(stringResource(R.string.crash_share))
                    }
                }
                HorizontalDivider()
            }
        }
    }
}
