package io.github.testertanim.pulsewave.ui.lyrics

import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.testertanim.pulsewave.R
import io.github.testertanim.pulsewave.lyrics.LyricLine
import io.github.testertanim.pulsewave.lyrics.Lyrics
import io.github.testertanim.pulsewave.lyrics.lineAt
import io.github.testertanim.pulsewave.playback.PlayerState
import io.github.testertanim.pulsewave.ui.common.Message
import io.github.testertanim.pulsewave.ui.player.MiniPlayer
import kotlinx.coroutines.delay

/** After scrolling by hand, how long the list stays where it was put. */
private const val LEFT_ALONE_MS = 4_000L

data class LyricsActions(
    val back: () -> Unit,
    val retry: () -> Unit,
    val seekTo: (Long) -> Unit,
    val togglePlayPause: () -> Unit,
    val next: () -> Unit,
    val openNowPlaying: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsScreen(
    page: LyricsPage,
    state: PlayerState,
    /** Read repeatedly to follow the song. */
    positionMs: () -> Long,
    snackbar: SnackbarHostState,
    actions: LyricsActions,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.lyrics)) },
                navigationIcon = {
                    IconButton(onClick = actions.back) {
                        Icon(
                            painterResource(R.drawable.ic_back),
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
            )
        },
        bottomBar = {
            state.current?.let { song ->
                MiniPlayer(
                    song = song,
                    isPlaying = state.isPlaying,
                    hasNext = state.hasNext,
                    onTogglePlayPause = actions.togglePlayPause,
                    onNext = actions.next,
                    onOpen = actions.openNowPlaying,
                    modifier = Modifier.navigationBarsPadding(),
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val space = Modifier
            .fillMaxSize()
            .padding(padding)
        when (page) {
            LyricsPage.Loading -> Box(space, contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            LyricsPage.NothingPlaying -> Message(stringResource(R.string.nothing_playing), space)
            LyricsPage.Missing -> Message(stringResource(R.string.lyrics_missing), space)
            LyricsPage.Failed -> Message(
                stringResource(R.string.lyrics_failed),
                space,
                action = stringResource(R.string.try_again),
                onAction = actions.retry,
            )
            is LyricsPage.Shown -> when (val lyrics = page.lyrics) {
                is Lyrics.Plain -> Text(
                    lyrics.text,
                    modifier = space
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                )
                is Lyrics.Synced -> SyncedLyrics(lyrics.lines, positionMs, actions.seekTo, space)
            }
        }
    }
}

/** Marks the line being sung and keeps it in view. Tapping a line plays from there. */
@Composable
private fun SyncedLyrics(
    lines: List<LyricLine>,
    positionMs: () -> Long,
    seekTo: (Long) -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val list = rememberLazyListState()
    val dragged by list.interactionSource.collectIsDraggedAsState()
    var current by remember(lines) { mutableIntStateOf(lines.lineAt(positionMs())) }

    LaunchedEffect(lines, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                current = lines.lineAt(positionMs())
                delay(200)
            }
        }
    }

    BoxWithConstraints(modifier) {
        // The line being sung sits a third of the way down.
        val above = with(LocalDensity.current) { (maxHeight / 3).roundToPx() }
        // A list moved by hand is left where it was put for a while.
        var byHand by remember { mutableStateOf(false) }
        LaunchedEffect(dragged) {
            if (dragged) {
                byHand = true
            } else if (byHand) {
                delay(LEFT_ALONE_MS)
                byHand = false
            }
        }

        // Jump to the line on opening; glide after that.
        var opened by remember(lines) { mutableStateOf(false) }
        LaunchedEffect(current, byHand, above) {
            if (byHand) return@LaunchedEffect
            val index = current.coerceAtLeast(0)
            // The system's "remove animations" setting.
            val still = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
            if (still || !opened) {
                list.scrollToItem(index, -above)
                opened = true
            } else {
                list.animateScrollToItem(index, -above)
            }
        }

        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            itemsIndexed(lines) { index, line ->
                val sung = index == current
                Text(
                    line.text.ifEmpty { "♪" },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClickLabel = stringResource(R.string.lyrics_play_from_here)) {
                            seekTo(line.timeMs)
                        }
                        .semantics { selected = sung }
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = if (sung) FontWeight.Bold else FontWeight.Normal,
                    color = if (sung) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
