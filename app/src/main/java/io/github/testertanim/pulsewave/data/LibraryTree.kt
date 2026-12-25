package io.github.testertanim.pulsewave.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.testertanim.pulsewave.R
import io.github.testertanim.pulsewave.core.model.SearchIndex
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.playback.Choice
import io.github.testertanim.pulsewave.playback.MediaTree
import io.github.testertanim.pulsewave.playback.TreeItem
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

private const val ROOT = "root"
private const val RECENT = "recent"
private const val PLAYLISTS = "playlists"
private const val FAVOURITES = "favourites"
private const val ALBUMS = "albums"
private const val ARTISTS = "artists"
private const val PLAYLIST = "playlist/"
private const val ALBUM = "album/"
private const val ARTIST = "artist/"
private const val FOUND = "found/"

/** Between a list and the song in it. Song IDs do not hold it. */
private const val IN_LIST = '|'

/** More than anyone reads while driving. */
private const val MOST_FOUND = 50

/** The library as Android Auto shows it: four lists, and what is in them. */
@Singleton
class LibraryTree @Inject constructor(
    @ApplicationContext private val context: Context,
    private val library: LibraryRepository,
    private val browse: BrowseRepository,
    private val playlists: PlaylistRepository,
    private val settings: AppSettings,
) : MediaTree {

    override suspend fun isOn(): Boolean = settings.androidAuto.first()

    override fun root() = folder(ROOT, R.string.app_name)

    override suspend fun children(id: String): List<TreeItem>? = when (id) {
        ROOT -> listOf(
            folder(RECENT, R.string.home_recently_played),
            folder(PLAYLISTS, R.string.tab_playlists),
            folder(ALBUMS, R.string.tab_albums),
            folder(ARTISTS, R.string.tab_artists),
        )
        PLAYLISTS -> listOf(folder(FAVOURITES, R.string.favourites)) +
            playlists.playlists.first().map { TreeItem("$PLAYLIST${it.id}", it.name, isFolder = true) }
        ALBUMS -> browse.albums.first()
            .map { TreeItem(ALBUM + it.id, it.title, it.artist, it.coverUri, isFolder = true) }
        ARTISTS -> browse.artists.first().map { TreeItem(ARTIST + it.id, it.name, isFolder = true) }
        else -> songsIn(id)?.map { it.toItem(id) }
    }

    override suspend fun item(id: String): TreeItem? {
        if (id == ROOT) return root()
        children(ROOT)?.find { it.id == id }?.let { return it }
        val list = id.substringBeforeLast(IN_LIST, "")
        return when {
            list.isNotEmpty() -> children(list)?.find { it.id == id }
            id == FAVOURITES || id.startsWith(PLAYLIST) -> children(PLAYLISTS)?.find { it.id == id }
            id.startsWith(ALBUM) -> children(ALBUMS)?.find { it.id == id }
            id.startsWith(ARTIST) -> children(ARTISTS)?.find { it.id == id }
            else -> null
        }
    }

    override suspend fun choice(id: String): Choice? {
        val songs = songsIn(id.substringBeforeLast(IN_LIST, "")) ?: return null
        val start = songs.indexOfFirst { it.id.value == id.substringAfterLast(IN_LIST) }
        return if (start < 0) null else Choice(songs, start)
    }

    override suspend fun search(query: String): List<TreeItem> =
        find(query).map { it.toItem(FOUND + query) }

    override suspend fun choiceFor(query: String): Choice? {
        val songs = if (query.isBlank()) {
            browse.recentlyPlayed.first().ifEmpty { library.songs.first() }
        } else {
            find(query)
        }
        return if (songs.isEmpty()) null else Choice(songs, 0)
    }

    /** Null if [list] is not a list of songs, or is gone. */
    private suspend fun songsIn(list: String): List<Song>? = when {
        list == RECENT -> browse.recentlyPlayed.first()
        list == FAVOURITES -> playlists.favourites.first().filter { it.available }.map { it.song }
        list.startsWith(PLAYLIST) -> list.removePrefix(PLAYLIST).toLongOrNull()
            ?.let { playlists.playlist(it).first() }
            ?.songs?.filter { it.available }?.map { it.song }
        list.startsWith(ALBUM) -> browse.album(list.removePrefix(ALBUM)).first()?.songs
        list.startsWith(ARTIST) -> browse.artist(list.removePrefix(ARTIST)).first()?.songs
        list.startsWith(FOUND) -> find(list.removePrefix(FOUND))
        else -> null
    }

    private suspend fun find(query: String): List<Song> {
        val songs = library.songs.first()
        return withContext(Dispatchers.Default) {
            SearchIndex(songs, Song::title) { listOf(it.artist, it.album) }.find(query).take(MOST_FOUND)
        }
    }

    private fun Song.toItem(list: String) =
        TreeItem("$list$IN_LIST${id.value}", title, artist, coverUri, isFolder = false)

    private fun folder(id: String, title: Int) =
        TreeItem(id, context.getString(title), isFolder = true)
}
