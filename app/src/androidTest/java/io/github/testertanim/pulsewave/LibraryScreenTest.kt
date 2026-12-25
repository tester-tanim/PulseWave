package io.github.testertanim.pulsewave

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import io.github.testertanim.pulsewave.core.model.Album
import io.github.testertanim.pulsewave.core.model.Artist
import io.github.testertanim.pulsewave.core.model.Genre
import io.github.testertanim.pulsewave.core.model.LibrarySorting
import io.github.testertanim.pulsewave.core.model.Playlist
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.core.model.SongSort
import io.github.testertanim.pulsewave.core.model.Sorting
import io.github.testertanim.pulsewave.ui.common.Content
import io.github.testertanim.pulsewave.ui.library.Access
import io.github.testertanim.pulsewave.ui.library.GateActions
import io.github.testertanim.pulsewave.ui.library.LibraryActions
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
    private var sorted: LibrarySorting? = null

    private fun show(
        access: Access = Access.Granted,
        state: LibraryState = LibraryState.Ready(songs),
    ) {
        compose.setContent {
            PulseWaveTheme {
                LibraryScreen(
                    access = access,
                    state = state,
                    albums = Content.Ready(
                        listOf(Album("local:7", "An album", null, true, null, null, 2)),
                    ),
                    artists = Content.Ready(listOf(Artist("someone", "Someone", 1))),
                    genres = Content.Ready(listOf(Genre("Folk", 2))),
                    sorting = LibrarySorting(),
                    playlists = listOf(Playlist(4, "Road trip", 2)),
                    favouriteCount = 1,
                    currentSong = null,
                    actions = LibraryActions(
                        play = { _, index -> events += "play $index" },
                        openAlbum = { events += "album $it" },
                        openArtist = { events += "artist $it" },
                        openGenre = { events += "genre $it" },
                        sort = { sorted = it },
                        retryList = {},
                        gate = GateActions(
                            allowAccess = { events += "allow" },
                            openSettings = { events += "settings" },
                            retry = {},
                            chooseFolders = { events += "folders" },
                        ),
                        more = { events += "menu ${it.title}" },
                        openPlaylist = { events += "playlist $it" },
                        openFavourites = { events += "favourites" },
                        createPlaylist = { events += "create $it" },
                    ),
                    buttons = {},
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
    fun theTabsLeadToAlbumsArtistsAndGenres() {
        show()

        compose.onNodeWithText("Albums").performClick()
        compose.onNodeWithText("An album").performClick()
        compose.onNodeWithText("Artists").performClick()
        compose.onNodeWithText("Someone").performClick()
        compose.onNodeWithText("Genres").performClick()
        compose.onNodeWithText("Folk").performClick()

        assertEquals(listOf("album local:7", "artist someone", "genre Folk"), events)
    }

    @Test
    fun aSongHasAMenu() {
        show()

        compose.onNodeWithContentDescription("More options for First").performClick()

        assertEquals(listOf("menu First"), events)
    }

    @Test
    fun thePlaylistsTabOpensAndMakesPlaylists() {
        show()

        compose.onNodeWithText("Playlists").performScrollTo().performClick()
        compose.onNodeWithText("Favourites").performClick()
        compose.onNodeWithText("Road trip").performClick()
        compose.onNodeWithText("New playlist").performClick()
        compose.onNodeWithText("Create").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("  Rain songs ")
        compose.onNodeWithText("Create").performClick()

        assertEquals(listOf("favourites", "playlist 4", "create Rain songs"), events)
    }

    @Test
    fun theSortMenuChangesTheOrder() {
        show()

        compose.onNodeWithContentDescription("Sort").performClick()
        compose.onNodeWithText("Date added").performClick()
        assertEquals(Sorting(SongSort.DateAdded), sorted?.songs)

        compose.onNodeWithContentDescription("Sort").performClick()
        compose.onNodeWithText("Reverse order").performClick()
        assertEquals(Sorting(SongSort.Title, reversed = true), sorted?.songs)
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
