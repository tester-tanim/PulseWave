package io.github.testertanim.pulsewave.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.testertanim.pulsewave.playback.PlayerState
import io.github.testertanim.pulsewave.ui.player.MiniPlayer

/** What the mini player can do. */
data class MiniPlayerActions(
    val togglePlayPause: () -> Unit,
    val next: () -> Unit,
    val open: () -> Unit,
)

/**
 * The frame around the screens: the mini player, and the way between Home, Library and
 * Search. That is a bar at the bottom, or a rail at the side of a wide screen.
 */
@Composable
internal fun MainShell(
    /** False on screens that fill the window, such as Now Playing. */
    framed: Boolean,
    showTabs: Boolean,
    tab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    playerState: PlayerState,
    player: MiniPlayerActions,
    snackbar: SnackbarHostState,
    content: @Composable (PaddingValues) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 600.dp
        val rail = framed && showTabs && wide
        val bar = framed && showTabs && !wide
        val current = playerState.current.takeIf { framed }

        Row(Modifier.fillMaxSize()) {
            if (rail) {
                NavigationRail {
                    MainTab.entries.forEach {
                        NavigationRailItem(
                            selected = it == tab,
                            onClick = { onSelectTab(it) },
                            icon = { Icon(painterResource(it.icon), contentDescription = null) },
                            label = { Text(stringResource(it.title)) },
                        )
                    }
                }
            }
            Scaffold(
                modifier = Modifier
                    .weight(1f)
                    // The rail has already made room for what is at the start edge.
                    .then(
                        if (rail) {
                            Modifier.consumeWindowInsets(
                                WindowInsets.safeDrawing.only(WindowInsetsSides.Start),
                            )
                        } else {
                            Modifier
                        },
                    ),
                // The screens inside look after the edges of the window themselves.
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = {
                    if (framed) {
                        SnackbarHost(
                            snackbar,
                            if (bar || current != null) Modifier else Modifier.navigationBarsPadding(),
                        )
                    }
                },
                bottomBar = {
                    Column {
                        if (current != null) {
                            MiniPlayer(
                                song = current,
                                isPlaying = playerState.isPlaying,
                                hasNext = playerState.hasNext,
                                onTogglePlayPause = player.togglePlayPause,
                                onNext = player.next,
                                onOpen = player.open,
                                modifier = if (bar) Modifier else Modifier.navigationBarsPadding(),
                            )
                        }
                        if (bar) {
                            NavigationBar {
                                MainTab.entries.forEach {
                                    NavigationBarItem(
                                        selected = it == tab,
                                        onClick = { onSelectTab(it) },
                                        icon = {
                                            Icon(painterResource(it.icon), contentDescription = null)
                                        },
                                        label = { Text(stringResource(it.title)) },
                                    )
                                }
                            }
                        }
                    }
                },
                content = content,
            )
        }
    }
}
