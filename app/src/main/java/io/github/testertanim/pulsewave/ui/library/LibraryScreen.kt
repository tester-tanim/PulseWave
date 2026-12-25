package io.github.testertanim.pulsewave.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.testertanim.pulsewave.R
import io.github.testertanim.pulsewave.core.model.Album
import io.github.testertanim.pulsewave.core.model.AlbumSort
import io.github.testertanim.pulsewave.core.model.Artist
import io.github.testertanim.pulsewave.core.model.ArtistSort
import io.github.testertanim.pulsewave.core.model.Genre
import io.github.testertanim.pulsewave.core.model.GenreSort
import io.github.testertanim.pulsewave.core.model.Playlist
import io.github.testertanim.pulsewave.core.model.LibrarySorting
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.core.model.SongSort
import io.github.testertanim.pulsewave.ui.common.AlbumCard
import io.github.testertanim.pulsewave.ui.common.Content
import io.github.testertanim.pulsewave.ui.common.Loaded
import io.github.testertanim.pulsewave.ui.common.MenuTarget
import io.github.testertanim.pulsewave.ui.common.Message
import io.github.testertanim.pulsewave.ui.common.SongRow
import io.github.testertanim.pulsewave.ui.playlist.PlaylistsTab
import kotlinx.coroutines.launch

private enum class LibraryTab(val title: Int) {
    Songs(R.string.tab_songs),
    Albums(R.string.tab_albums),
    Artists(R.string.tab_artists),
    Genres(R.string.tab_genres),
    Playlists(R.string.tab_playlists),
}

/** Everything that can be done on the library screen. */
data class LibraryActions(
    val play: (List<Song>, Int) -> Unit,
    val openAlbum: (String) -> Unit,
    val openArtist: (String) -> Unit,
    val openGenre: (String) -> Unit,
    val sort: (LibrarySorting) -> Unit,
    val retryList: () -> Unit,
    val gate: GateActions,
    val more: (MenuTarget) -> Unit,
    val openPlaylist: (Long) -> Unit,
    val openFavourites: () -> Unit,
    val createPlaylist: (String) -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    access: Access,
    state: LibraryState,
    albums: Content<List<Album>>,
    artists: Content<List<Artist>>,
    genres: Content<List<Genre>>,
    sorting: LibrarySorting,
    playlists: List<Playlist>,
    favouriteCount: Int,
    currentSong: SongId?,
    actions: LibraryActions,
    buttons: @Composable RowScope.() -> Unit,
) {
    val pager = rememberPagerState { LibraryTab.entries.size }
    val scope = rememberCoroutineScope()
    val ready = access == Access.Granted && state is LibraryState.Ready

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.nav_library)) },
                actions = {
                    if (ready) {
                        SortButton(LibraryTab.entries[pager.currentPage], sorting, actions.sort)
                    }
                    buttons()
                },
            )
        },
    ) { padding ->
        val content = Modifier
            .fillMaxSize()
            .padding(padding)
        LibraryGate(access, state, actions.gate, content) { library ->
            Column(content) {
                ScrollableTabRow(selectedTabIndex = pager.currentPage, edgePadding = 8.dp) {
                    LibraryTab.entries.forEach { tab ->
                        Tab(
                            selected = pager.currentPage == tab.ordinal,
                            onClick = { scope.launch { pager.animateScrollToPage(tab.ordinal) } },
                            text = { Text(stringResource(tab.title)) },
                        )
                    }
                }
                HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
                    val whole = Modifier.fillMaxSize()
                    when (LibraryTab.entries[page]) {
                        LibraryTab.Songs -> Songs(library.songs, sorting, currentSong, actions)
                        LibraryTab.Albums -> Loaded(albums, actions.retryList, whole) {
                            Albums(it, sorting, actions.openAlbum)
                        }
                        LibraryTab.Artists -> Loaded(artists, actions.retryList, whole) {
                            Artists(it, sorting, actions.openArtist)
                        }
                        LibraryTab.Genres -> Loaded(genres, actions.retryList, whole) {
                            Genres(it, sorting, actions.openGenre)
                        }
                        LibraryTab.Playlists -> PlaylistsTab(
                            playlists = playlists,
                            favouriteCount = favouriteCount,
                            onOpenFavourites = actions.openFavourites,
                            onOpen = actions.openPlaylist,
                            onCreate = actions.createPlaylist,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SortButton(tab: LibraryTab, sorting: LibrarySorting, onSort: (LibrarySorting) -> Unit) {
    when (tab) {
        LibraryTab.Songs -> SortMenu(
            listOf(
                SongSort.Title to R.string.sort_title,
                SongSort.Artist to R.string.sort_artist,
                SongSort.Album to R.string.sort_album,
                SongSort.DateAdded to R.string.sort_date_added,
                SongSort.Duration to R.string.sort_duration,
            ),
            sorting.songs,
        ) { onSort(sorting.copy(songs = it)) }
        LibraryTab.Albums -> SortMenu(
            listOf(
                AlbumSort.Title to R.string.sort_title,
                AlbumSort.Artist to R.string.sort_artist,
                AlbumSort.Year to R.string.sort_year,
                AlbumSort.DateAdded to R.string.sort_date_added,
            ),
            sorting.albums,
        ) { onSort(sorting.copy(albums = it)) }
        LibraryTab.Artists -> SortMenu(
            listOf(
                ArtistSort.Name to R.string.sort_name,
                ArtistSort.SongCount to R.string.sort_song_count,
            ),
            sorting.artists,
        ) { onSort(sorting.copy(artists = it)) }
        LibraryTab.Genres -> SortMenu(
            listOf(
                GenreSort.Name to R.string.sort_name,
                GenreSort.SongCount to R.string.sort_song_count,
            ),
            sorting.genres,
        ) { onSort(sorting.copy(genres = it)) }
        // In the order of their names.
        LibraryTab.Playlists -> Unit
    }
}

/**
 * A new order starts at the top. The same order keeps its place, also after a visit to
 * another screen.
 */
@Composable
private fun listState(order: Any) =
    rememberSaveable(order.toString(), saver = LazyListState.Saver) { LazyListState() }

@Composable
private fun Songs(
    songs: List<Song>,
    sorting: LibrarySorting,
    currentSong: SongId?,
    actions: LibraryActions,
) {
    CentredList(listState(sorting.songs)) {
        itemsIndexed(songs, key = { _, song -> song.id.value }) { index, song ->
            SongRow(
                song,
                isCurrent = song.id == currentSong,
                onClick = { actions.play(songs, index) },
                onMore = { actions.more(MenuTarget(song.title, listOf(song))) },
            )
        }
    }
}

@Composable
private fun Albums(albums: List<Album>, sorting: LibrarySorting, onOpen: (String) -> Unit) {
    if (albums.isEmpty()) {
        Message(stringResource(R.string.albums_empty), Modifier.fillMaxSize())
        return
    }
    val grid = rememberSaveable(sorting.albums.toString(), saver = LazyGridState.Saver) {
        LazyGridState()
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        state = grid,
        contentPadding = PaddingValues(8.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(albums, key = { it.id }) { album ->
            AlbumCard(album, onClick = { onOpen(album.id) })
        }
    }
}

@Composable
private fun Artists(artists: List<Artist>, sorting: LibrarySorting, onOpen: (String) -> Unit) {
    if (artists.isEmpty()) {
        Message(stringResource(R.string.artists_empty), Modifier.fillMaxSize())
        return
    }
    CentredList(listState(sorting.artists)) {
        items(artists, key = { it.id }) { artist ->
            NamedRow(artist.name, artist.songCount) { onOpen(artist.id) }
        }
    }
}

@Composable
private fun Genres(genres: List<Genre>, sorting: LibrarySorting, onOpen: (String) -> Unit) {
    if (genres.isEmpty()) {
        Message(stringResource(R.string.genres_empty), Modifier.fillMaxSize())
        return
    }
    CentredList(listState(sorting.genres)) {
        items(genres, key = { it.name }) { genre ->
            NamedRow(genre.name, genre.songCount) { onOpen(genre.name) }
        }
    }
}

@Composable
private fun CentredList(
    state: LazyListState,
    content: LazyListScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            state = state,
            content = content,
        )
    }
}

@Composable
private fun NamedRow(name: String, songCount: Int, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = { Text(name) },
        supportingContent = {
            Text(pluralStringResource(R.plurals.song_count, songCount, songCount))
        },
    )
}
