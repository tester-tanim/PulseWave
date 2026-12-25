package io.github.testertanim.pulsewave.data

import io.github.testertanim.pulsewave.core.model.Album
import io.github.testertanim.pulsewave.core.model.Artist
import io.github.testertanim.pulsewave.core.model.Genre
import io.github.testertanim.pulsewave.core.model.Song
import kotlinx.coroutines.flow.Flow

data class AlbumContents(val album: Album, val songs: List<Song>)

data class ArtistContents(val name: String, val albums: List<Album>, val songs: List<Song>)

/** The library seen by album, artist, genre and history. Hidden folders are left out. */
interface BrowseRepository {
    val albums: Flow<List<Album>>
    val artists: Flow<List<Artist>>
    val genres: Flow<List<Genre>>

    val recentlyPlayed: Flow<List<Song>>
    val recentlyAdded: Flow<List<Song>>
    val mostPlayed: Flow<List<Song>>

    /** Null once none of its songs can be shown. */
    fun album(id: String): Flow<AlbumContents?>

    /** Null once none of their songs can be shown. */
    fun artist(id: String): Flow<ArtistContents?>

    fun genre(name: String): Flow<List<Song>>
}
