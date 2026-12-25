package io.github.testertanim.pulsewave

import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.playback.CurrentSong
import io.github.testertanim.pulsewave.playback.PlayerState
import io.github.testertanim.pulsewave.ui.MainShell
import io.github.testertanim.pulsewave.ui.MainTab
import io.github.testertanim.pulsewave.ui.MiniPlayerActions
import io.github.testertanim.pulsewave.ui.theme.PulseWaveTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The frame around the screens: the mini player and the tabs. */
class MiniPlayerTest {

    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<String>()

    private fun show(framed: Boolean = true) {
        compose.setContent {
            PulseWaveTheme {
                MainShell(
                    framed = framed,
                    showTabs = true,
                    tab = MainTab.Home,
                    onSelectTab = { events += it.name },
                    playerState = PlayerState(
                        current = CurrentSong(SongId("local:9"), "Loaded", null, null),
                        isPlaying = true,
                        hasNext = true,
                    ),
                    player = MiniPlayerActions(
                        togglePlayPause = { events += "toggle" },
                        next = { events += "next" },
                        open = { events += "open" },
                    ),
                    snackbar = SnackbarHostState(),
                ) { Text("The screen") }
            }
        }
    }

    @Test
    fun theMiniPlayerControlsPlayback() {
        show()

        compose.onNodeWithContentDescription("Pause").performClick()
        compose.onNodeWithContentDescription("Next song").performClick()
        compose.onNodeWithText("Loaded").performClick()

        assertEquals(listOf("toggle", "next", "open"), events)
    }

    @Test
    fun theTabsLeadToSearchAndLibrary() {
        show()

        compose.onNodeWithText("Search").performClick()
        compose.onNodeWithText("Library").performClick()

        assertEquals(listOf("Search", "Library"), events)
    }

    @Test
    fun aFullScreenHasNeither() {
        show(framed = false)

        compose.onNodeWithText("Loaded").assertDoesNotExist()
        compose.onNodeWithText("Library").assertDoesNotExist()
        compose.onNodeWithText("The screen").assertExists()
    }
}
