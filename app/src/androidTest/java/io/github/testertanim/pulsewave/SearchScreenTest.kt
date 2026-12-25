package io.github.testertanim.pulsewave

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import io.github.testertanim.pulsewave.core.model.Artist
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.ui.common.Content
import io.github.testertanim.pulsewave.ui.library.Access
import io.github.testertanim.pulsewave.ui.library.GateActions
import io.github.testertanim.pulsewave.ui.library.LibraryState
import io.github.testertanim.pulsewave.ui.search.SearchActions
import io.github.testertanim.pulsewave.ui.search.SearchResults
import io.github.testertanim.pulsewave.ui.search.SearchScreen
import io.github.testertanim.pulsewave.ui.theme.PulseWaveTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SearchScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val song =
        Song(SongId("local:1"), "নদীর গান", "অরণ্য", null, 61_000, "content://1", null)
    private val results = mutableStateOf<Content<SearchResults>>(Content.Loading)
    private val events = mutableListOf<String>()

    private fun show() {
        compose.setContent {
            PulseWaveTheme {
                SearchScreen(
                    access = Access.Granted,
                    state = LibraryState.Ready(listOf(song)),
                    results = results.value,
                    currentSong = null,
                    actions = SearchActions(
                        search = { query ->
                            val found = query.isNotEmpty() && query in song.title
                            results.value = Content.Ready(
                                SearchResults(
                                    query,
                                    if (found) listOf(song) else emptyList(),
                                    emptyList(),
                                    if (found) listOf(Artist("a", "অরণ্য দল", 1)) else emptyList(),
                                ),
                            )
                        },
                        play = { songs, index -> events += "play ${songs[index].title}" },
                        openAlbum = {},
                        openArtist = { events += "artist $it" },
                        retry = {},
                        gate = GateActions({}, {}, {}, {}),
                        more = { events += "menu ${it.title}" },
                    ),
                )
            }
        }
    }

    @Test
    fun typingShowsResultsThatCanBeOpenedAndPlayed() {
        show()

        compose.onNode(hasSetTextAction()).performTextInput("নদী")
        compose.onNodeWithText("নদীর গান").performClick()
        compose.onNodeWithText("অরণ্য দল").performClick()

        assertEquals(listOf("play নদীর গান", "artist a"), events)
    }

    @Test
    fun itSaysWhenNothingMatchesAndCanBeCleared() {
        show()

        compose.onNode(hasSetTextAction()).performTextInput("zzz")
        compose.onNodeWithText("Nothing matches “zzz”.").assertExists()

        compose.onNodeWithContentDescription("Clear search").performClick()
        compose.onNodeWithText("Search your songs, albums and artists.").assertExists()
    }
}
