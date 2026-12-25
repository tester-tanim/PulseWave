package io.github.testertanim.pulsewave.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.testertanim.pulsewave.R
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.core.model.SongId

/** The songs that a menu was opened for. */
data class MenuTarget(
    val title: String,
    val songs: List<Song>,
    /** The playlist the song is listed in, so that it can be taken out. */
    val fromPlaylist: Long? = null,
    /** False for a song whose file is gone. */
    val playable: Boolean = true,
)

/** What the song menu can do. */
data class SongSheetActions(
    val playNext: (List<Song>) -> Unit,
    val addToQueue: (List<Song>) -> Unit,
    val addToPlaylist: (List<SongId>) -> Unit,
    val setFavourite: (SongId, Boolean) -> Unit,
    val removeFromPlaylist: (Long, SongId) -> Unit,
    val editTags: (SongId) -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongSheet(
    target: MenuTarget,
    favourites: Set<SongId>,
    actions: SongSheetActions,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(
                target.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .semantics { heading() },
            )

            fun choose(action: () -> Unit) {
                onDismiss()
                action()
            }
            if (target.playable) {
                Choice(R.drawable.ic_next, R.string.play_next) {
                    choose { actions.playNext(target.songs) }
                }
                Choice(R.drawable.ic_queue, R.string.add_to_queue) {
                    choose { actions.addToQueue(target.songs) }
                }
            }
            Choice(R.drawable.ic_playlist_add, R.string.add_to_playlist) {
                choose { actions.addToPlaylist(target.songs.map { it.id }) }
            }
            target.songs.singleOrNull()?.let { song ->
                val favourite = song.id in favourites
                Choice(
                    if (favourite) R.drawable.ic_favourite else R.drawable.ic_favourite_off,
                    if (favourite) R.string.remove_from_favourites else R.string.add_to_favourites,
                ) {
                    choose { actions.setFavourite(song.id, !favourite) }
                }
                // Only files on this phone can be changed.
                if (target.playable && song.id.source == "local") {
                    Choice(R.drawable.ic_edit, R.string.tags_edit) {
                        choose { actions.editTags(song.id) }
                    }
                }
                target.fromPlaylist?.let { playlist ->
                    Choice(R.drawable.ic_close, R.string.remove_from_playlist) {
                        choose { actions.removeFromPlaylist(playlist, song.id) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Choice(@DrawableRes icon: Int, label: Int, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = { Icon(painterResource(icon), contentDescription = null) },
        headlineContent = { Text(stringResource(label)) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}
