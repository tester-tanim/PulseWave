package io.github.testertanim.pulsewave.ui.lyrics

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.testertanim.pulsewave.R
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.data.LyricsStyle
import io.github.testertanim.pulsewave.lyrics.Lyrics
import io.github.testertanim.pulsewave.lyrics.OnlineProblem
import io.github.testertanim.pulsewave.playback.PlayerState
import io.github.testertanim.pulsewave.ui.common.Message
import io.github.testertanim.pulsewave.ui.player.MiniPlayer
import io.github.testertanim.pulsewave.ui.player.Option
import io.github.testertanim.pulsewave.ui.player.Sheet
import java.text.NumberFormat
import kotlin.math.abs

/** How far one tap moves the words. */
private const val TIMING_STEP_MS = 250L

/** More than this means that they are the words of another recording. */
private const val LARGEST_OFFSET_MS = 30_000L

data class LyricsActions(
    val back: () -> Unit,
    val retry: () -> Unit,
    val seekTo: (Long) -> Unit,
    val togglePlayPause: () -> Unit,
    val next: () -> Unit,
    val openNowPlaying: () -> Unit,
    val findOnline: (SongId) -> Unit,
    val setStyle: (LyricsStyle) -> Unit,
    val setOffset: (SongId, Long) -> Unit,
    val removeSaved: (SongId) -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsScreen(
    page: LyricsPage,
    style: LyricsStyle,
    state: PlayerState,
    /** Read repeatedly to follow the song. */
    positionMs: () -> Long,
    snackbar: SnackbarHostState,
    actions: LyricsActions,
) {
    var menu by remember { mutableStateOf(false) }
    var timing by rememberSaveable { mutableStateOf(false) }
    val synced = (page as? LyricsPage.Shown)?.takeIf { it.lyrics is Lyrics.Synced }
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
                actions = {
                    if (page is LyricsPage.Shown) {
                        IconButton(onClick = { menu = true }) {
                            Icon(
                                painterResource(R.drawable.ic_more),
                                contentDescription = stringResource(R.string.lyrics_options),
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            Column(Modifier.navigationBarsPadding()) {
                if (timing && synced != null) {
                    TimingBar(
                        synced.offsetMs,
                        onChange = { actions.setOffset(synced.song, it) },
                        onDone = { timing = false },
                    )
                }
                state.current?.let { song ->
                    MiniPlayer(
                        song = song,
                        isPlaying = state.isPlaying,
                        hasNext = state.hasNext,
                        onTogglePlayPause = actions.togglePlayPause,
                        onNext = actions.next,
                        onOpen = actions.openNowPlaying,
                    )
                }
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
            is LyricsPage.Missing -> Message(
                page.problem?.let { stringResource(it.words()) }
                    ?: stringResource(R.string.lyrics_missing),
                space,
                action = stringResource(R.string.lyrics_find_online),
                onAction = { actions.findOnline(page.song) },
            )
            LyricsPage.Failed -> Message(
                stringResource(R.string.lyrics_failed),
                space,
                action = stringResource(R.string.try_again),
                onAction = actions.retry,
            )
            is LyricsPage.Shown -> when (val lyrics = page.lyrics) {
                is Lyrics.Plain -> PlainLyrics(lyrics.text, style, space)
                is Lyrics.Synced -> SyncedLyrics(
                    lines = lyrics.lines,
                    style = style,
                    positionMs = { positionMs() + page.offsetMs },
                    seekTo = { actions.seekTo((it - page.offsetMs).coerceAtLeast(0)) },
                    modifier = space,
                )
            }
        }
    }

    if (menu && page is LyricsPage.Shown) {
        OptionsSheet(
            page = page,
            style = style,
            actions = actions,
            onTiming = { timing = true },
            onDismiss = { menu = false },
        )
    }
}

/** Moves the words against the music, while both can be watched. */
@Composable
private fun TimingBar(offsetMs: Long, onChange: (Long) -> Unit, onDone: () -> Unit) {
    fun moveBy(step: Long) =
        onChange((offsetMs + step).coerceIn(-LARGEST_OFFSET_MS, LARGEST_OFFSET_MS))
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                timingLabel(offsetMs),
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { moveBy(-TIMING_STEP_MS) }) {
                    Text(stringResource(R.string.lyrics_later))
                }
                TextButton(onClick = { moveBy(TIMING_STEP_MS) }) {
                    Text(stringResource(R.string.lyrics_sooner))
                }
                TextButton(onClick = { onChange(0) }, enabled = offsetMs != 0L) {
                    Text(stringResource(R.string.lyrics_timing_reset))
                }
                TextButton(onClick = onDone) { Text(stringResource(R.string.done)) }
            }
        }
    }
}

@Composable
private fun timingLabel(offsetMs: Long): String {
    if (offsetMs == 0L) return stringResource(R.string.lyrics_timing_none)
    val seconds = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 2 }
        .format(abs(offsetMs) / 1_000.0)
    return stringResource(
        if (offsetMs > 0) R.string.lyrics_timing_sooner else R.string.lyrics_timing_later,
        seconds,
    )
}

@Composable
private fun OptionsSheet(
    page: LyricsPage.Shown,
    style: LyricsStyle,
    actions: LyricsActions,
    onTiming: () -> Unit,
    onDismiss: () -> Unit,
) {
    fun choose(action: () -> Unit) {
        onDismiss()
        action()
    }
    Sheet(stringResource(R.string.lyrics_options), onDismiss) {
        Action(R.string.lyrics_find_other) { choose { actions.findOnline(page.song) } }
        if (page.lyrics is Lyrics.Synced) {
            Action(R.string.lyrics_timing) { choose(onTiming) }
        }
        if (page.saved) {
            Action(R.string.lyrics_remove) { choose { actions.removeSaved(page.song) } }
        }
        Text(
            stringResource(R.string.lyrics_style),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
        )
        LyricsStyle.entries.forEach { offered ->
            Option(stringResource(offered.label()), chosen = offered == style) {
                choose { actions.setStyle(offered) }
            }
        }
    }
}

@Composable
private fun Action(label: Int, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(label)) },
        modifier = Modifier.clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

private fun LyricsStyle.label() = when (this) {
    LyricsStyle.List -> R.string.lyrics_style_list
    LyricsStyle.Large -> R.string.lyrics_style_large
    LyricsStyle.Focus -> R.string.lyrics_style_focus
}

internal fun OnlineProblem.words() = when (this) {
    OnlineProblem.Network -> R.string.lyrics_problem_network
    OnlineProblem.Busy -> R.string.lyrics_problem_busy
    OnlineProblem.Server -> R.string.lyrics_problem_server
}
