package io.github.testertanim.pulsewave.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.testertanim.pulsewave.R
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.playback.PlayerState
import io.github.testertanim.pulsewave.ui.player.CoverArt
import io.github.testertanim.pulsewave.ui.player.MiniPlayer
import io.github.testertanim.pulsewave.ui.player.formatDuration

enum class Access { Granted, Needed, Blocked }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    access: Access,
    state: LibraryState,
    playerState: PlayerState,
    snackbar: SnackbarHostState,
    onAllowAccess: () -> Unit,
    onOpenSettings: () -> Unit,
    onRetry: () -> Unit,
    onPlay: (List<Song>, Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenFolders: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = onOpenFolders) {
                        Icon(
                            painterResource(R.drawable.ic_folder),
                            contentDescription = stringResource(R.string.folders_title),
                        )
                    }
                    IconButton(onClick = onOpenAbout) {
                        Icon(
                            painterResource(R.drawable.ic_info),
                            contentDescription = stringResource(R.string.about_title),
                        )
                    }
                },
            )
        },
        bottomBar = {
            playerState.current?.let { current ->
                MiniPlayer(
                    song = current,
                    isPlaying = playerState.isPlaying,
                    hasNext = playerState.hasNext,
                    onTogglePlayPause = onTogglePlayPause,
                    onNext = onNext,
                    onOpen = onOpenNowPlaying,
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val content = Modifier
            .fillMaxSize()
            .padding(padding)
        when {
            access == Access.Needed -> Message(
                text = stringResource(R.string.library_permission_needed),
                modifier = content,
                action = stringResource(R.string.library_allow_access),
                onAction = onAllowAccess,
            )
            access == Access.Blocked -> Message(
                text = stringResource(R.string.library_permission_blocked),
                modifier = content,
                action = stringResource(R.string.library_open_settings),
                onAction = onOpenSettings,
            )
            state is LibraryState.Loading -> Column(
                content,
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            ) {
                CircularProgressIndicator()
                Text(stringResource(R.string.library_scanning))
            }
            state is LibraryState.Failed -> Message(
                text = stringResource(R.string.library_failed),
                modifier = content,
                action = stringResource(R.string.try_again),
                onAction = onRetry,
            )
            state is LibraryState.Empty -> Message(
                text = stringResource(R.string.library_empty),
                modifier = content,
                action = stringResource(R.string.try_again),
                onAction = onRetry,
            )
            state is LibraryState.AllHidden -> Message(
                text = stringResource(R.string.library_all_hidden),
                modifier = content,
                action = stringResource(R.string.folders_choose),
                onAction = onOpenFolders,
            )
            state is LibraryState.Ready -> Box(content, contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxSize(),
                ) {
                    itemsIndexed(state.songs, key = { _, song -> song.id.value }) { index, song ->
                        SongRow(
                            song = song,
                            isCurrent = song.id == playerState.current?.id,
                            onClick = { onPlay(state.songs, index) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SongRow(song: Song, isCurrent: Boolean, onClick: () -> Unit) {
    val nowPlaying = stringResource(R.string.now_playing)
    val artist = song.artist ?: stringResource(R.string.unknown_artist)
    ListItem(
        modifier = Modifier
            .clickable(onClick = onClick)
            .semantics { if (isCurrent) stateDescription = nowPlaying },
        leadingContent = { CoverArt(song.coverUri, Modifier.size(48.dp)) },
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
            )
        },
        supportingContent = { Text(artist, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = { Text(formatDuration(song.durationMs)) },
    )
}

@Composable
private fun Message(
    text: String,
    modifier: Modifier,
    action: String,
    onAction: () -> Unit,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Text(text, textAlign = TextAlign.Center)
        Button(onClick = onAction) { Text(action) }
    }
}
