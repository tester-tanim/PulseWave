package io.github.testertanim.pulsewave.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import io.github.testertanim.pulsewave.R
import io.github.testertanim.pulsewave.core.model.RepeatMode
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.data.NowPlayingLook
import io.github.testertanim.pulsewave.data.Skin
import io.github.testertanim.pulsewave.playback.CurrentSong
import io.github.testertanim.pulsewave.playback.PlayerController
import io.github.testertanim.pulsewave.playback.PlayerState
import kotlinx.coroutines.delay

/** What Now Playing can do besides controlling playback. */
data class NowPlayingActions(
    val back: () -> Unit,
    val openQueue: () -> Unit,
    val setFavourite: (SongId, Boolean) -> Unit,
    val addToPlaylist: (SongId) -> Unit,
    val openLyrics: () -> Unit,
)

@Composable
fun NowPlayingScreen(
    player: PlayerController,
    snackbar: SnackbarHostState,
    favourites: Set<SongId>,
    actions: NowPlayingActions,
    look: NowPlayingLook = NowPlayingLook(),
    onChangeLook: (NowPlayingLook) -> Unit = {},
) {
    val state by player.state.collectAsStateWithLifecycle()
    var choosingLook by rememberSaveable { mutableStateOf(false) }
    CoverColours(state.current?.coverUri, on = look.coverColours) {
        NowPlayingPage(
            player, state, snackbar, favourites, actions, look.skin,
            onChooseLook = { choosingLook = true },
        )
        if (choosingLook) LookSheet(look, onChangeLook) { choosingLook = false }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NowPlayingPage(
    player: PlayerController,
    state: PlayerState,
    snackbar: SnackbarHostState,
    favourites: Set<SongId>,
    actions: NowPlayingActions,
    skin: Skin,
    onChooseLook: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.now_playing)) },
                navigationIcon = {
                    IconButton(onClick = actions.back) {
                        Icon(
                            painterResource(R.drawable.ic_back),
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onChooseLook) {
                        Icon(
                            painterResource(R.drawable.ic_skin),
                            contentDescription = stringResource(R.string.skin_title),
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val song = state.current
        if (song == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.nothing_playing))
            }
            return@Scaffold
        }
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            // Side by side needs room for the buttons in one half; otherwise stack and scroll.
            if (maxWidth > maxHeight && maxWidth >= 480.dp) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(32.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SkinArt(
                        skin,
                        song,
                        state.isPlaying,
                        state.durationMs,
                        positionMs = { player.positionMs },
                        Modifier
                            .weight(1f, fill = false)
                            .padding(vertical = 16.dp)
                            .aspectRatio(1f, matchHeightConstraintsFirst = true),
                    )
                    Controls(
                        player,
                        state,
                        song,
                        favourite = song.id in favourites,
                        actions,
                        Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                    )
                }
            } else {
                Column(
                    Modifier
                        .widthIn(max = 480.dp)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    SkinArt(
                        skin,
                        song,
                        state.isPlaying,
                        state.durationMs,
                        positionMs = { player.positionMs },
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f),
                    )
                    Controls(
                        player,
                        state,
                        song,
                        favourite = song.id in favourites,
                        actions,
                        Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Controls(
    player: PlayerController,
    state: PlayerState,
    song: CurrentSong,
    favourite: Boolean,
    actions: NowPlayingActions,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            song.title,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Text(
            song.artist ?: stringResource(R.string.unknown_artist),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        PulseLine(
            isPlaying = state.isPlaying,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .height(48.dp),
        )
        Progress(player, state.durationMs, song)
        TransportButtons(player, state)
        SongButtons(player, state, song, favourite, actions)
    }
}

@Composable
private fun Progress(player: PlayerController, durationMs: Long, song: CurrentSong) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var position by remember(song.id) { mutableLongStateOf(player.positionMs) }
    var dragged by remember(song.id) { mutableStateOf<Float?>(null) }

    LaunchedEffect(song.id, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                position = player.positionMs
                delay(500)
            }
        }
    }

    val fraction = dragged
        ?: if (durationMs > 0) (position.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    // The player can stop a moment past the length in the file's tags, as at the end of a
    // song when the sleep timer pauses there.
    val shownPosition = dragged?.let { (it * durationMs).toLong() }
        ?: if (durationMs > 0) position.coerceAtMost(durationMs) else position
    val label = stringResource(R.string.song_position)
    val spoken = stringResource(
        R.string.song_position_value,
        formatDuration(shownPosition),
        formatDuration(durationMs),
    )

    Slider(
        value = fraction,
        onValueChange = { dragged = it },
        onValueChangeFinished = {
            dragged?.let {
                position = (it * durationMs).toLong()
                player.seekTo(position)
            }
            dragged = null
        },
        enabled = durationMs > 0,
        modifier = Modifier.semantics {
            contentDescription = label
            stateDescription = spoken
        },
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(formatDuration(shownPosition), style = MaterialTheme.typography.labelMedium)
        Text(formatDuration(durationMs), style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun TransportButtons(player: PlayerController, state: PlayerState) {
    Row(
        Modifier
            .widthIn(max = 400.dp)
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconToggleButton(checked = state.shuffle, onCheckedChange = player::setShuffle) {
            Icon(
                painterResource(R.drawable.ic_shuffle),
                contentDescription = stringResource(R.string.shuffle),
            )
        }
        IconButton(onClick = player::previous, modifier = Modifier.size(52.dp)) {
            Icon(
                painterResource(R.drawable.ic_previous),
                contentDescription = stringResource(R.string.previous_song),
                modifier = Modifier.size(32.dp),
            )
        }
        FilledIconButton(onClick = player::togglePlayPause, modifier = Modifier.size(72.dp)) {
            Icon(
                painterResource(if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                contentDescription = stringResource(
                    if (state.isPlaying) R.string.pause else R.string.play,
                ),
                modifier = Modifier.size(36.dp),
            )
        }
        IconButton(
            onClick = player::next,
            enabled = state.hasNext,
            modifier = Modifier.size(52.dp),
        ) {
            Icon(
                painterResource(R.drawable.ic_next),
                contentDescription = stringResource(R.string.next_song),
                modifier = Modifier.size(32.dp),
            )
        }
        IconButton(onClick = { player.setRepeat(state.repeat.next()) }) {
            Icon(
                painterResource(
                    if (state.repeat == RepeatMode.One) {
                        R.drawable.ic_repeat_one
                    } else {
                        R.drawable.ic_repeat
                    },
                ),
                contentDescription = stringResource(
                    when (state.repeat) {
                        RepeatMode.Off -> R.string.repeat_off
                        RepeatMode.All -> R.string.repeat_all
                        RepeatMode.One -> R.string.repeat_one
                    },
                ),
                tint = if (state.repeat == RepeatMode.Off) {
                    LocalContentColor.current
                } else {
                    MaterialTheme.colorScheme.primary
                },
            )
        }
    }
}

/** What can be done with the current song, and how it plays. */
@Composable
private fun SongButtons(
    player: PlayerController,
    state: PlayerState,
    song: CurrentSong,
    favourite: Boolean,
    actions: NowPlayingActions,
) {
    var choosingSpeed by rememberSaveable { mutableStateOf(false) }
    var choosingSleep by rememberSaveable { mutableStateOf(false) }
    Row(
        Modifier
            .widthIn(max = 400.dp)
            .fillMaxWidth()
            .padding(bottom = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconToggleButton(
            checked = favourite,
            onCheckedChange = { actions.setFavourite(song.id, it) },
        ) {
            Icon(
                painterResource(
                    if (favourite) R.drawable.ic_favourite else R.drawable.ic_favourite_off,
                ),
                contentDescription = stringResource(R.string.favourite),
            )
        }
        IconButton(onClick = { actions.addToPlaylist(song.id) }) {
            Icon(
                painterResource(R.drawable.ic_playlist_add),
                contentDescription = stringResource(R.string.add_to_playlist),
            )
        }
        IconButton(onClick = actions.openLyrics) {
            Icon(
                painterResource(R.drawable.ic_lyrics),
                contentDescription = stringResource(R.string.lyrics),
            )
        }
        // The speed is shown as it is, so that a changed one is never a surprise.
        val speed = speedLabel(state.speed)
        val speedName = stringResource(R.string.speed_is, speed)
        TextButton(
            onClick = { choosingSpeed = true },
            modifier = Modifier.semantics { contentDescription = speedName },
        ) {
            Text(
                speed,
                color = if (state.speed == 1f) {
                    LocalContentColor.current
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
        IconButton(onClick = { choosingSleep = true }) {
            Icon(
                painterResource(R.drawable.ic_sleep),
                contentDescription = stringResource(
                    if (state.sleep == null) R.string.sleep_timer else R.string.sleep_timer_on,
                ),
                tint = if (state.sleep == null) {
                    LocalContentColor.current
                } else {
                    MaterialTheme.colorScheme.primary
                },
            )
        }
        IconButton(onClick = actions.openQueue) {
            Icon(
                painterResource(R.drawable.ic_queue),
                contentDescription = stringResource(R.string.queue),
            )
        }
    }
    if (choosingSpeed) {
        SpeedSheet(state.speed, player::setSpeed) { choosingSpeed = false }
    }
    if (choosingSleep) {
        SleepSheet(state.sleep, player::setSleep) { choosingSleep = false }
    }
}
