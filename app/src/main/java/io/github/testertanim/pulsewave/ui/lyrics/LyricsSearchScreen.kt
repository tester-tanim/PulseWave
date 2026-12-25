package io.github.testertanim.pulsewave.ui.lyrics

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.testertanim.pulsewave.R
import io.github.testertanim.pulsewave.data.LyricsQuery
import io.github.testertanim.pulsewave.lyrics.OnlineLyrics
import io.github.testertanim.pulsewave.ui.common.Message
import io.github.testertanim.pulsewave.ui.player.formatDuration
import io.github.testertanim.pulsewave.ui.settings.Page

@Composable
fun LyricsSearchScreen(
    query: LyricsQuery,
    stage: SearchStage,
    snackbar: SnackbarHostState,
    onEdit: (LyricsQuery) -> Unit,
    onSearch: () -> Unit,
    onChoose: (OnlineLyrics) -> Unit,
    onBack: () -> Unit,
) {
    val focus = LocalFocusManager.current
    fun search() {
        focus.clearFocus()
        onSearch()
    }
    Page(stringResource(R.string.lyrics_find_online), onBack, snackbar) { padding ->
        // One list, so that the fields can scroll away on a small screen.
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding(),
        ) {
            item {
                Column(
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Field(R.string.tags_title, query.title, ::search) {
                        onEdit(query.copy(title = it))
                    }
                    Field(R.string.tags_artist, query.artist, ::search) {
                        onEdit(query.copy(artist = it))
                    }
                    Button(
                        onClick = ::search,
                        enabled = query.title.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.nav_search)) }
                    Text(
                        stringResource(R.string.lyrics_search_privacy),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            when (stage) {
                SearchStage.Waiting -> Unit
                SearchStage.Searching -> item {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) { CircularProgressIndicator() }
                }
                is SearchStage.Failed -> item { Words(stage.problem.words()) }
                is SearchStage.Results -> {
                    if (stage.lyrics.isEmpty()) item { Words(R.string.lyrics_search_nothing) }
                    items(stage.lyrics, key = { it.id }) { Result(it) { onChoose(it) } }
                }
            }
        }
    }
}

@Composable
private fun Words(text: Int) {
    Text(stringResource(text), Modifier.padding(16.dp))
}

@Composable
private fun Result(lyrics: OnlineLyrics, onChoose: () -> Unit) {
    ListItem(
        headlineContent = { Text(lyrics.title) },
        supportingContent = {
            Column {
                Text(listOfNotNull(lyrics.artist, lyrics.album).joinToString(" · "))
                Text(
                    stringResource(
                        if (lyrics.synced != null) R.string.lyrics_synced else R.string.lyrics_plain,
                    ),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        },
        trailingContent = { Text(formatDuration(lyrics.durationMs)) },
        modifier = Modifier.clickable(
            onClickLabel = stringResource(R.string.lyrics_use),
            onClick = onChoose,
        ),
    )
}

@Composable
private fun Field(label: Int, value: String, onSearch: () -> Unit, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        modifier = Modifier.fillMaxWidth(),
    )
}
