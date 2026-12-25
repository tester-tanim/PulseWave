package io.github.testertanim.pulsewave.ui.home

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.testertanim.pulsewave.R
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.ui.common.Content
import io.github.testertanim.pulsewave.ui.common.CoverCard
import io.github.testertanim.pulsewave.ui.common.Loaded
import io.github.testertanim.pulsewave.ui.common.SectionTitle
import io.github.testertanim.pulsewave.ui.library.Access
import io.github.testertanim.pulsewave.ui.library.GateActions
import io.github.testertanim.pulsewave.ui.library.LibraryGate
import io.github.testertanim.pulsewave.ui.library.LibraryState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    access: Access,
    state: LibraryState,
    sections: Content<HomeSections>,
    currentSong: SongId?,
    onPlay: (List<Song>, Int) -> Unit,
    onRetry: () -> Unit,
    gate: GateActions,
    buttons: @Composable RowScope.() -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(title = { Text(stringResource(R.string.app_name)) }, actions = buttons)
        },
    ) { padding ->
        val content = Modifier
            .fillMaxSize()
            .padding(padding)
        LibraryGate(access, state, gate, content) {
            Loaded(sections, onRetry, content) { home ->
                LazyColumn(content) {
                    item { SectionTitle(stringResource(R.string.home_recently_played)) }
                    item {
                        if (home.recentlyPlayed.isEmpty()) {
                            Text(
                                stringResource(R.string.home_history_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        } else {
                            Songs(home.recentlyPlayed, currentSong, onPlay)
                        }
                    }
                    item { SectionTitle(stringResource(R.string.home_recently_added)) }
                    item { Songs(home.recentlyAdded, currentSong, onPlay) }
                    if (home.mostPlayed.isNotEmpty()) {
                        item { SectionTitle(stringResource(R.string.home_most_played)) }
                        item { Songs(home.mostPlayed, currentSong, onPlay) }
                    }
                }
            }
        }
    }
}

/** A row that scrolls sideways. Tapping a song plays the row from there. */
@Composable
private fun Songs(songs: List<Song>, currentSong: SongId?, onPlay: (List<Song>, Int) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 8.dp)) {
        itemsIndexed(songs, key = { _, song -> song.id.value }) { index, song ->
            CoverCard(
                coverUri = song.coverUri,
                title = song.title,
                subtitle = song.artist ?: stringResource(R.string.unknown_artist),
                onClick = { onPlay(songs, index) },
                modifier = Modifier.width(144.dp),
                isCurrent = song.id == currentSong,
            )
        }
    }
}
