package io.github.testertanim.pulsewave

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.ui.common.Content
import io.github.testertanim.pulsewave.ui.home.HomeScreen
import io.github.testertanim.pulsewave.ui.home.HomeSections
import io.github.testertanim.pulsewave.ui.library.Access
import io.github.testertanim.pulsewave.ui.library.GateActions
import io.github.testertanim.pulsewave.ui.library.LibraryState
import io.github.testertanim.pulsewave.ui.theme.PulseWaveTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class HomeScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private fun song(number: Int, title: String) =
        Song(SongId("local:$number"), title, null, null, 1000, "content://$number", null)

    private val events = mutableListOf<String>()

    private fun show(sections: HomeSections) {
        compose.setContent {
            PulseWaveTheme {
                HomeScreen(
                    access = Access.Granted,
                    state = LibraryState.Ready(sections.recentlyAdded),
                    sections = Content.Ready(sections),
                    currentSong = null,
                    onPlay = { songs, index -> events += "${songs.size} songs from $index" },
                    onRetry = {},
                    gate = GateActions({}, {}, {}, {}),
                    buttons = {},
                )
            }
        }
    }

    @Test
    fun beforeAnythingIsPlayedItSaysWhereSongsWillShow() {
        show(HomeSections(emptyList(), listOf(song(1, "New one")), emptyList()))

        compose.onNodeWithText("Songs you play will show up here.").assertExists()
        compose.onNodeWithText("Most played").assertDoesNotExist()
    }

    @Test
    fun tappingASongPlaysItsRowFromThere() {
        show(
            HomeSections(
                recentlyPlayed = listOf(song(1, "Played")),
                recentlyAdded = listOf(song(2, "Newest"), song(3, "Older")),
                mostPlayed = emptyList(),
            ),
        )

        compose.onNodeWithText("Older").performClick()

        assertEquals(listOf("2 songs from 1"), events)
    }
}
