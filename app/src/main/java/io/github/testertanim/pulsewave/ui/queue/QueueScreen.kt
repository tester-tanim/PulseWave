package io.github.testertanim.pulsewave.ui.queue

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.testertanim.pulsewave.R
import io.github.testertanim.pulsewave.playback.QueueItem
import io.github.testertanim.pulsewave.ui.common.Message
import io.github.testertanim.pulsewave.ui.common.MoveHandle
import io.github.testertanim.pulsewave.ui.common.ReorderableList
import io.github.testertanim.pulsewave.ui.player.CoverArt

/** What can be done on the queue screen. Songs are named by their place in the queue. */
data class QueueActions(
    val play: (Long) -> Unit,
    val move: (Long, Int) -> Unit,
    val remove: (Long) -> Unit,
    val back: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueScreen(queue: List<QueueItem>, currentKey: Long?, actions: QueueActions) {
    val list = rememberLazyListState()
    var scrolled by rememberSaveable { mutableStateOf(false) }
    // Opens at the current song. After that the listener decides where to look.
    LaunchedEffect(queue.isEmpty()) {
        if (scrolled || queue.isEmpty()) return@LaunchedEffect
        val current = queue.indexOfFirst { it.key == currentKey }
        if (current > 0) list.scrollToItem(current)
        scrolled = true
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.queue)) },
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
    ) { padding ->
        val content = Modifier
            .fillMaxSize()
            .padding(padding)
        if (queue.isEmpty()) {
            Message(stringResource(R.string.queue_empty), content)
            return@Scaffold
        }
        Box(content, contentAlignment = Alignment.TopCenter) {
            ReorderableList(
                items = queue,
                key = { it.key },
                onMove = { item, to -> actions.move(item.key, to) },
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize(),
                state = list,
            ) { item, move ->
                QueueRow(item, item.key == currentKey, move, actions)
            }
        }
    }
}

@Composable
private fun QueueRow(item: QueueItem, isCurrent: Boolean, move: MoveHandle, actions: QueueActions) {
    val nowPlaying = stringResource(R.string.now_playing)
    ListItem(
        modifier = Modifier
            .clickable { actions.play(item.key) }
            .semantics {
                customActions = move.actions
                if (isCurrent) stateDescription = nowPlaying
            },
        colors = if (isCurrent) {
            ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        } else {
            ListItemDefaults.colors()
        },
        leadingContent = { CoverArt(item.coverUri, Modifier.size(48.dp)) },
        headlineContent = { Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Text(
                item.artist ?: stringResource(R.string.unknown_artist),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { actions.remove(item.key) }) {
                    Icon(
                        painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.remove_from_queue, item.title),
                    )
                }
                DragHandle(move)
            }
        },
    )
}

/** TalkBack moves rows with their custom actions, so it has no use for this. */
@Composable
internal fun DragHandle(move: MoveHandle) {
    Box(
        move.drag
            .size(48.dp)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(R.drawable.ic_drag), contentDescription = null)
    }
}
