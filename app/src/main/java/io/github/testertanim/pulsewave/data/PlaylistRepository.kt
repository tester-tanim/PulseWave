package io.github.testertanim.pulsewave.data

import io.github.testertanim.pulsewave.core.model.ListedSong
import io.github.testertanim.pulsewave.core.model.Playlist
import io.github.testertanim.pulsewave.core.model.SongId
import kotlinx.coroutines.flow.Flow

data class PlaylistContents(val name: String, val songs: List<ListedSong>)

/** The listener's own lists: playlists and favourites. */
interface PlaylistRepository {
    val playlists: Flow<List<Playlist>>
    val favouriteIds: Flow<Set<SongId>>

    /** The newest favourite first. */
    val favourites: Flow<List<ListedSong>>

    /** Null once the playlist has been deleted. */
    fun playlist(id: Long): Flow<PlaylistContents?>

    suspend fun create(name: String): Long
    suspend fun rename(id: Long, name: String)
    suspend fun delete(id: Long)

    /** Adds the songs that are not there yet and returns how many that was. */
    suspend fun add(id: Long, songs: List<SongId>): Int

    suspend fun remove(id: Long, song: SongId)

    /** [songs] names every song of the playlist, in the new order. */
    suspend fun reorder(id: Long, songs: List<SongId>)

    suspend fun setFavourite(song: SongId, favourite: Boolean)
}
