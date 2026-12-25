package io.github.testertanim.pulsewave

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.playback.CurrentSong
import io.github.testertanim.pulsewave.playback.PlayerState
import io.github.testertanim.pulsewave.ui.library.Access
import io.github.testertanim.pulsewave.ui.library.LibraryScreen
import io.github.testertanim.pulsewave.ui.library.LibraryState
import io.github.testertanim.pulsewave.ui.theme.PulseWaveTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class LibraryScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val songs = listOf(
        Song(SongId("local:1"), "First", "Someone", null, 61_000, "content://1", null),
        Song(SongId("local:2"), "দ্বিতীয় গান", null, null, 62_000, "content://2", null),
    )

    private val events = mutableListOf<String>()

    private fun show(
        access: Access = Access.Granted,
        playerState: PlayerState = PlayerState(),
        state: LibraryState = LibraryState.Ready(songs),
    ) {
        compose.setContent {
            PulseWaveTheme {
                LibraryScreen(
                    access = access,
                    state = state,
                    playerState = playerState,
                    snackbar = SnackbarHostState(),
                    onAllowAccess = { events += "allow" },
                    onOpenSettings = { events += "settings" },
                    onRetry = {},
                    onPlay = { _, index -> events += "play $index" },
                    onTogglePlayPause = { events += "toggle" },
                    onNext = { events += "next" },
                    onOpenNowPlaying = { events += "open" },
                    onOpenFolders = { events += "folders" },
                    onOpenAbout = {},
                )
            }
        }
    }

    @Test
    fun tappingASongPlaysIt() {
        show()

        compose.onNodeWithText("দ্বিতীয় গান").performClick()

        assertEquals(listOf("play 1"), events)
    }

    @Test
    fun miniPlayerControlsPlayback() {
        show(
            playerState = PlayerState(
                current = CurrentSong(SongId("local:9"), "Loaded", null, null),
                isPlaying = true,
                hasNext = true,
            ),
        )

        compose.onNodeWithContentDescription("Pause").performClick()
        compose.onNodeWithContentDescription("Next song").performClick()
        compose.onNodeWithText("Loaded").performClick()

        assertEquals(listOf("toggle", "next", "open"), events)
    }

    @Test
    fun whenEveryFolderIsOffItOffersToChoose() {
        show(state = LibraryState.AllHidden)

        compose.onNodeWithText("Choose folders").performClick()

        assertEquals(listOf("folders"), events)
    }

    @Test
    fun withoutPermissionItAsksForAccess() {
        show(access = Access.Needed)

        compose.onNodeWithText("Allow access").performClick()

        assertEquals(listOf("allow"), events)
    }
}
