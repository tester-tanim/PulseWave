package io.github.testertanim.pulsewave.data

import io.github.testertanim.pulsewave.core.database.LibraryDao
import io.github.testertanim.pulsewave.core.model.Album
import io.github.testertanim.pulsewave.core.model.Artist
import io.github.testertanim.pulsewave.core.model.Genre
import io.github.testertanim.pulsewave.core.model.LibrarySorting
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.core.model.Sorting
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/** How many songs each row on the home screen holds. */
private const val HOME_ROW = 20

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultBrowseRepository @Inject constructor(
    private val dao: LibraryDao,
    private val settings: LibrarySettings,
) : BrowseRepository {

    override val albums: Flow<List<Album>> =
        sorted({ it.albums }) { hidden, sort ->
            dao.albums(hidden, sort).map { rows -> rows.map { it.toAlbum() } }
        }

    override val artists: Flow<List<Artist>> =
        sorted({ it.artists }) { hidden, sort ->
            dao.artists(hidden, sort).map { rows ->
                rows.map { Artist(it.artist.id, it.artist.name, it.songCount) }
            }
        }

    override val genres: Flow<List<Genre>> =
        sorted({ it.genres }) { hidden, sort ->
            dao.genres(hidden, sort).map { rows -> rows.map { Genre(it.name, it.songCount) } }
        }

    override val recentlyPlayed: Flow<List<Song>> =
        visible { dao.recentlyPlayed(it, HOME_ROW).map { rows -> rows.toSongs() } }

    override val recentlyAdded: Flow<List<Song>> =
        visible { dao.recentlyAdded(it, HOME_ROW).map { rows -> rows.toSongs() } }

    override val mostPlayed: Flow<List<Song>> =
        visible { dao.mostPlayed(it, HOME_ROW).map { rows -> rows.toSongs() } }

    override fun album(id: String): Flow<AlbumContents?> = visible { hidden ->
        combine(dao.album(id, hidden), dao.albumSongs(id, hidden)) { album, songs ->
            album?.let { AlbumContents(it.toAlbum(), songs.toSongs()) }
        }
    }

    override fun artist(id: String): Flow<ArtistContents?> = visible { hidden ->
        combine(
            dao.artistName(id),
            dao.artistAlbums(id, hidden),
            dao.artistSongs(id, hidden),
        ) { name, albums, songs ->
            if (name == null || songs.isEmpty()) {
                null
            } else {
                ArtistContents(name, albums.map { it.toAlbum() }, songs.toSongs())
            }
        }
    }

    override fun genre(name: String): Flow<List<Song>> =
        visible { dao.genreSongs(name, it).map { rows -> rows.toSongs() } }

    /** Asks the database again whenever a folder is switched on or off. */
    private fun <T> visible(query: (hidden: List<String>) -> Flow<T>): Flow<T> =
        settings.hiddenFolders
            .flatMapLatest { query(it.toList()) }
            .flowOn(Dispatchers.Default)

    /** The same for a list whose order can be chosen. */
    private fun <S : Enum<S>, T> sorted(
        chosen: (LibrarySorting) -> Sorting<S>,
        query: (hidden: List<String>, sort: String) -> Flow<List<T>>,
    ): Flow<List<T>> =
        combine(
            settings.hiddenFolders,
            settings.sorting.map(chosen).distinctUntilChanged(),
            ::Pair,
        )
            .flatMapLatest { (hidden, sorting) ->
                query(hidden.toList(), sorting.by.name).map {
                    if (sorting.reversed) it.asReversed() else it
                }
            }
            .flowOn(Dispatchers.Default)
}
