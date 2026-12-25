package io.github.testertanim.pulsewave

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.testertanim.pulsewave.core.model.ListedSong
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.ui.common.Content
import io.github.testertanim.pulsewave.ui.common.MenuTarget
import io.github.testertanim.pulsewave.ui.common.SongSheet
import io.github.testertanim.pulsewave.ui.common.SongSheetActions
import io.github.testertanim.pulsewave.ui.playlist.PlaylistActions
import io.github.testertanim.pulsewave.ui.playlist.PlaylistPage
import io.github.testertanim.pulsewave.ui.playlist.PlaylistScreen
import io.github.testertanim.pulsewave.ui.theme.PulseWaveTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** A playlist page and the menu of its songs. */
class PlaylistScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<String>()

    private fun song(number: Int, title: String) =
        Song(SongId("local:$number"), title, null, null, 61_000, "content://$number", null)

    private val songs = listOf(
        ListedSong(song(1, "Gone away"), available = false),
        ListedSong(song(2, "Second"), available = true),
        ListedSong(song(3, "Third"), available = true),
    )

    private fun show(page: PlaylistPage = PlaylistPage.Shown(4, "Road trip", songs)) {
        compose.setContent {
            PulseWaveTheme {
                PlaylistScreen(
                    page = Content.Ready(page),
                    currentSong = null,
                    actions = PlaylistActions(
                        play = { list, index -> events += "play ${list[index].title} of ${list.size}" },
                        more = { events += "menu ${it.title} ${it.fromPlaylist} ${it.playable}" },
                        rename = { id, name -> events += "rename $id $name" },
                        delete = { events += "delete $it" },
                        reorder = { _, _ -> },
                        back = { events += "back" },
                        retry = {},
                    ),
                )
            }
        }
    }

    @Test
    fun onlyTheSongsThatAreThereCanBePlayed() {
        show()

        compose.onNodeWithText("File not found").assertExists()
        compose.onNodeWithText("Gone away").performClick()
        compose.onNodeWithText("Third").performClick()
        compose.onNodeWithText("Play all").performClick()
        compose.onNodeWithContentDescription("More options for Gone away").performClick()

        assertEquals(
            listOf("play Third of 2", "play Second of 2", "menu Gone away 4 false"),
            events,
        )
    }

    @Test
    fun deletingAsksFirstAndLeaves() {
        show()

        compose.onNodeWithContentDescription("More options for Road trip").performClick()
        compose.onNodeWithText("Delete playlist").performClick()
        compose.onNodeWithText("Delete").performClick()

        assertEquals(listOf("delete 4", "back"), events)
    }

    @Test
    fun emptyFavouritesSayHowToAddSome() {
        show(PlaylistPage.Shown(null, null, emptyList()))

        compose.onNodeWithText("Favourites").assertExists()
        compose.onNodeWithText("Songs you mark as favourites show up here.").assertExists()
        compose.onNodeWithContentDescription("More options for Favourites").assertDoesNotExist()
    }

    @Test
    fun theSongMenuOffersWhatFitsTheSong() {
        val song = songs[1].song
        compose.setContent {
            PulseWaveTheme {
                SongSheet(
                    target = MenuTarget(song.title, listOf(song), fromPlaylist = 4),
                    favourites = setOf(song.id),
                    actions = SongSheetActions(
                        playNext = { events += "next ${it.size}" },
                        addToQueue = { events += "queue" },
                        addToPlaylist = { events += "add" },
                        setFavourite = { _, on -> events += "favourite $on" },
                        removeFromPlaylist = { playlist, id -> events += "remove $playlist ${id.value}" },
                        editTags = { events += "edit ${it.value}" },
                    ),
                    onDismiss = {},
                )
            }
        }

        listOf(
            "Play next",
            "Add to queue",
            "Add to playlist",
            "Remove from favourites",
            "Remove from playlist",
        ).forEach { compose.onNodeWithText(it).performClick() }

        assertEquals(
            listOf("next 1", "queue", "add", "favourite false", "remove 4 local:2"),
            events,
        )
    }
}
