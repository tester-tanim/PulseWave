package io.github.testertanim.pulsewave.ui.playlist

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.testertanim.pulsewave.R
import io.github.testertanim.pulsewave.core.model.ListedSong
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.ui.common.Content
import io.github.testertanim.pulsewave.ui.common.Loaded
import io.github.testertanim.pulsewave.ui.common.MenuTarget
import io.github.testertanim.pulsewave.ui.common.Message
import io.github.testertanim.pulsewave.ui.common.MoreButton
import io.github.testertanim.pulsewave.ui.common.MoveHandle
import io.github.testertanim.pulsewave.ui.common.NameDialog
import io.github.testertanim.pulsewave.ui.common.ReorderableList
import io.github.testertanim.pulsewave.ui.player.CoverArt
import io.github.testertanim.pulsewave.ui.queue.DragHandle

/** Everything that can be done on a playlist page. */
data class PlaylistActions(
    val play: (List<Song>, Int) -> Unit,
    val more: (MenuTarget) -> Unit,
    val rename: (Long, String) -> Unit,
    val delete: (Long) -> Unit,
    val reorder: (Long, List<SongId>) -> Unit,
    val back: () -> Unit,
    val retry: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistScreen(page: Content<PlaylistPage>, currentSong: SongId?, actions: PlaylistActions) {
    val shown = (page as? Content.Ready)?.value as? PlaylistPage.Shown
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val title = shown?.let { it.name ?: stringResource(R.string.favourites) }
                    Text(title.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                navigationIcon = {
                    IconButton(onClick = actions.back) {
                        Icon(
                            painterResource(R.drawable.ic_back),
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
                actions = {
                    val id = shown?.id
                    val name = shown?.name
                    if (id != null && name != null) EditMenu(id, name, actions)
                },
            )
        },
    ) { padding ->
        val content = Modifier
            .fillMaxSize()
            .padding(padding)
        Loaded(page, actions.retry, content) { loaded ->
            when (loaded) {
                PlaylistPage.Gone -> Message(stringResource(R.string.playlist_gone), content)
                is PlaylistPage.Shown -> Songs(loaded, currentSong, actions, content)
            }
        }
    }
}

@Composable
private fun Songs(
    page: PlaylistPage.Shown,
    currentSong: SongId?,
    actions: PlaylistActions,
    modifier: Modifier,
) {
    if (page.songs.isEmpty()) {
        val empty = if (page.id == null) R.string.favourites_empty else R.string.playlist_empty
        Message(stringResource(empty), modifier)
        return
    }
    val playable = page.songs.filter { it.available }.map { it.song }
    val header: @Composable () -> Unit = { Header(page.songs.size, playable, actions.play) }
    Box(modifier, contentAlignment = Alignment.TopCenter) {
        ReorderableList(
            items = page.songs,
            key = { it.song.id.value },
            onMove = { moved, to ->
                page.id?.let { id ->
                    val order = page.songs.map { it.song.id }.toMutableList()
                    order.remove(moved.song.id)
                    order.add(to, moved.song.id)
                    actions.reorder(id, order)
                }
            },
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            header = header,
        ) { listed, move ->
            ListedRow(
                listed,
                isCurrent = listed.song.id == currentSong,
                // Favourites keep the order in which they were added.
                move = move.takeIf { page.id != null },
                onClick = { actions.play(playable, playable.indexOf(listed.song)) },
                onMore = {
                    actions.more(
                        MenuTarget(
                            title = listed.song.title,
                            songs = listOf(listed.song),
                            fromPlaylist = page.id,
                            playable = listed.available,
                        ),
                    )
                },
            )
        }
    }
}

@Composable
private fun Header(songCount: Int, playable: List<Song>, onPlay: (List<Song>, Int) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(pluralStringResource(R.plurals.song_count, songCount, songCount))
        Button(onClick = { onPlay(playable, 0) }, enabled = playable.isNotEmpty()) {
            Icon(
                painterResource(R.drawable.ic_play),
                contentDescription = null,
                modifier = Modifier.padding(end = 8.dp),
            )
            Text(stringResource(R.string.play_all))
        }
    }
}

@Composable
private fun ListedRow(
    listed: ListedSong,
    isCurrent: Boolean,
    move: MoveHandle?,
    onClick: () -> Unit,
    onMore: () -> Unit,
) {
    val song = listed.song
    val nowPlaying = stringResource(R.string.now_playing)
    val faded = if (listed.available) 1f else 0.5f
    ListItem(
        modifier = Modifier
            .clickable(enabled = listed.available, onClick = onClick)
            .semantics {
                if (move != null) customActions = move.actions
                if (isCurrent) stateDescription = nowPlaying
            },
        leadingContent = {
            CoverArt(
                song.coverUri,
                Modifier
                    .size(48.dp)
                    .alpha(faded),
            )
        },
        headlineContent = {
            Text(
                song.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (isCurrent) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.alpha(faded),
            )
        },
        supportingContent = {
            val artist = song.artist ?: stringResource(R.string.unknown_artist)
            Text(
                if (listed.available) artist else stringResource(R.string.file_missing),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MoreButton(song.title, onMore)
                if (move != null) DragHandle(move)
            }
        },
    )
}

/** Renaming and deleting. */
@Composable
private fun EditMenu(id: Long, name: String, actions: PlaylistActions) {
    var open by remember { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }

    Box {
        MoreButton(name) { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.rename)) },
                onClick = {
                    open = false
                    renaming = true
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.delete_playlist)) },
                onClick = {
                    open = false
                    deleting = true
                },
            )
        }
    }
    if (renaming) {
        NameDialog(
            title = stringResource(R.string.rename),
            confirm = stringResource(R.string.save),
            initial = name,
            onConfirm = {
                renaming = false
                actions.rename(id, it)
            },
            onDismiss = { renaming = false },
        )
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(stringResource(R.string.delete_playlist_title, name)) },
            text = { Text(stringResource(R.string.delete_playlist_explanation)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleting = false
                        actions.delete(id)
                        actions.back()
                    },
                ) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}
