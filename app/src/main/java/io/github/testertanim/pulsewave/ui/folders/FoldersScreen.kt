package io.github.testertanim.pulsewave.ui.folders

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.testertanim.pulsewave.R

@Composable
fun FoldersRoute(viewModel: FoldersViewModel, snackbar: SnackbarHostState, onBack: () -> Unit) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.saveFailed.collect {
            snackbar.showSnackbar(context.getString(R.string.folders_save_failed))
        }
    }
    FoldersScreen(state, snackbar, onBack, viewModel::setIncluded)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoldersScreen(
    state: FoldersState,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onSetIncluded: (String, Boolean) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.folders_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painterResource(R.drawable.ic_back),
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val content = Modifier
            .fillMaxSize()
            .padding(padding)
        when {
            state is FoldersState.Loading -> Box(content, contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            state is FoldersState.Failed -> Notice(R.string.folders_failed, content)
            state is FoldersState.Ready && state.folders.isEmpty() ->
                Notice(R.string.folders_empty, content)
            state is FoldersState.Ready -> Box(content, contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxSize(),
                ) {
                    item {
                        Text(
                            stringResource(R.string.folders_explanation),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                    items(state.folders, key = { it.path }) { folder ->
                        val card = stringResource(R.string.folder_sd_card)
                        ListItem(
                            modifier = Modifier.toggleable(
                                value = folder.included,
                                role = Role.Switch,
                                onValueChange = { onSetIncluded(folder.path, it) },
                            ),
                            headlineContent = {
                                Text(
                                    folderLabel(
                                        folder.path,
                                        stringResource(R.string.folder_internal_storage),
                                    ) { card.format(it) },
                                )
                            },
                            supportingContent = {
                                Text(
                                    pluralStringResource(
                                        R.plurals.song_count,
                                        folder.songCount,
                                        folder.songCount,
                                    ),
                                )
                            },
                            // The whole row is the switch; this one only shows its state.
                            trailingContent = { Switch(folder.included, onCheckedChange = null) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Notice(text: Int, modifier: Modifier) {
    Box(modifier.padding(32.dp), contentAlignment = Alignment.Center) {
        Text(stringResource(text), textAlign = TextAlign.Center)
    }
}
