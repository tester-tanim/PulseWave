package io.github.testertanim.pulsewave.ui.lyrics

import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import io.github.testertanim.pulsewave.data.LyricsStyle
import io.github.testertanim.pulsewave.lyrics.LyricLine
import io.github.testertanim.pulsewave.lyrics.lineAt
import kotlinx.coroutines.delay

/** After scrolling by hand, how long the list stays where it was put. */
private const val LEFT_ALONE_MS = 4_000L

/** Shown for a stretch without singing. */
private const val GAP = "♪"

/** Words without times. With nothing to follow, only the size and side differ by style. */
@Composable
internal fun PlainLyrics(text: String, style: LyricsStyle, modifier: Modifier) {
    val large = style != LyricsStyle.List
    Text(
        text,
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        style = if (large) {
            MaterialTheme.typography.headlineSmall
        } else {
            MaterialTheme.typography.titleMedium
        },
        fontWeight = if (large) FontWeight.Bold else null,
        textAlign = if (large) TextAlign.Start else TextAlign.Center,
    )
}

/**
 * Follows the song. [positionMs] is where it is, and [seekTo] jumps, both on the clock of
 * the lines, so that a changed timing has already been counted in.
 */
@Composable
internal fun SyncedLyrics(
    lines: List<LyricLine>,
    style: LyricsStyle,
    positionMs: () -> Long,
    seekTo: (Long) -> Unit,
    modifier: Modifier,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val position by rememberUpdatedState(positionMs)
    var current by remember(lines) { mutableIntStateOf(lines.lineAt(positionMs())) }
    LaunchedEffect(lines, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                current = lines.lineAt(position())
                delay(200)
            }
        }
    }
    when (style) {
        LyricsStyle.Focus -> FocusedLine(lines, current, modifier)
        LyricsStyle.List, LyricsStyle.Large ->
            LineList(lines, current, large = style == LyricsStyle.Large, seekTo, modifier)
    }
}

/** Marks the line being sung and keeps it in view. Tapping a line plays from there. */
@Composable
private fun LineList(
    lines: List<LyricLine>,
    current: Int,
    large: Boolean,
    seekTo: (Long) -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val list = rememberLazyListState()
    val dragged by list.interactionSource.collectIsDraggedAsState()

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
        var opened by remember(lines, large) { mutableStateOf(false) }
        LaunchedEffect(current, byHand, above, large) {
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
                    line.text.ifEmpty { GAP },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClickLabel = stringResource(R.string.lyrics_play_from_here)) {
                            seekTo(line.timeMs)
                        }
                        .semantics { selected = sung }
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    style = if (large) {
                        MaterialTheme.typography.headlineMedium
                    } else {
                        MaterialTheme.typography.titleLarge
                    },
                    // The same weight throughout, or long lines would wrap anew when sung.
                    fontWeight = if (large || sung) FontWeight.Bold else FontWeight.Normal,
                    color = if (sung) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = if (large) TextAlign.Start else TextAlign.Center,
                )
            }
        }
    }
}

/** Only the line being sung, very large, and the one after it. */
@Composable
private fun FocusedLine(lines: List<LyricLine>, current: Int, modifier: Modifier) {
    AnimatedContent(
        targetState = current,
        // Compose shortens this to nothing when the system's animations are off.
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        contentAlignment = Alignment.Center,
        modifier = modifier,
        label = "line",
    ) { index ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                lines.getOrNull(index)?.text.orEmpty().ifEmpty { GAP },
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
            )
            Text(
                lines.getOrNull(index + 1)?.text.orEmpty(),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
