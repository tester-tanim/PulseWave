package io.github.testertanim.pulsewave.ui.playlist

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.testertanim.pulsewave.R
import io.github.testertanim.pulsewave.core.model.Playlist
import io.github.testertanim.pulsewave.ui.common.NameDialog

/** The favourites, a way to make a playlist, and the playlists. */
@Composable
fun PlaylistsTab(
    playlists: List<Playlist>,
    favouriteCount: Int,
    onOpenFavourites: () -> Unit,
    onOpen: (Long) -> Unit,
    onCreate: (String) -> Unit,
) {
    var naming by rememberSaveable { mutableStateOf(false) }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
        ) {
            item {
                ListItem(
                    modifier = Modifier.clickable(onClick = onOpenFavourites),
                    leadingContent = {
                        Icon(painterResource(R.drawable.ic_favourite), contentDescription = null)
                    },
                    headlineContent = { Text(stringResource(R.string.favourites)) },
                    supportingContent = { SongCount(favouriteCount) },
                )
            }
            item {
                ListItem(
                    modifier = Modifier.clickable { naming = true },
                    leadingContent = {
                        Icon(painterResource(R.drawable.ic_add), contentDescription = null)
                    },
                    headlineContent = { Text(stringResource(R.string.new_playlist)) },
                )
            }
            items(playlists, key = { it.id }) { playlist ->
                ListItem(
                    modifier = Modifier.clickable { onOpen(playlist.id) },
                    leadingContent = {
                        Icon(painterResource(R.drawable.ic_queue), contentDescription = null)
                    },
                    headlineContent = { Text(playlist.name) },
                    supportingContent = { SongCount(playlist.songCount) },
                )
            }
        }
    }
    if (naming) {
        NameDialog(
            title = stringResource(R.string.new_playlist),
            confirm = stringResource(R.string.create),
            onConfirm = {
                naming = false
                onCreate(it)
            },
            onDismiss = { naming = false },
        )
    }
}

@Composable
private fun SongCount(count: Int) = Text(pluralStringResource(R.plurals.song_count, count, count))
