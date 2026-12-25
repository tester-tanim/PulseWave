package io.github.testertanim.pulsewave.data

import io.github.testertanim.pulsewave.core.database.FavouriteEntity
import io.github.testertanim.pulsewave.core.database.PlaylistDao
import io.github.testertanim.pulsewave.core.database.PlaylistEntity
import io.github.testertanim.pulsewave.core.database.SongRow
import io.github.testertanim.pulsewave.core.model.ListedSong
import io.github.testertanim.pulsewave.core.model.Playlist
import io.github.testertanim.pulsewave.core.model.SongId
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

class DefaultPlaylistRepository @Inject constructor(
    private val dao: PlaylistDao,
) : PlaylistRepository {

    override val playlists: Flow<List<Playlist>> = dao.playlists()
        .map { rows -> rows.map { Playlist(it.id, it.name, it.songCount) } }

    override val favouriteIds: Flow<Set<SongId>> = dao.favouriteIds()
        .map { ids -> ids.mapTo(HashSet()) { SongId(it) } }

    override val favourites: Flow<List<ListedSong>> = dao.favourites()
        .map { it.listed() }
        .flowOn(Dispatchers.Default)

    override fun playlist(id: Long): Flow<PlaylistContents?> =
        combine(dao.name(id), dao.songs(id)) { name, songs ->
            name?.let { PlaylistContents(it, songs.listed()) }
        }.flowOn(Dispatchers.Default)

    override suspend fun create(name: String): Long =
        dao.create(PlaylistEntity(name = name, createdAt = System.currentTimeMillis()))

    override suspend fun rename(id: Long, name: String) = dao.rename(id, name)

    override suspend fun delete(id: Long) = dao.delete(id)

    override suspend fun add(id: Long, songs: List<SongId>): Int = dao.add(id, songs.map { it.value })

    override suspend fun remove(id: Long, song: SongId) = dao.remove(id, song.value)

    override suspend fun reorder(id: Long, songs: List<SongId>) =
        dao.reorder(id, songs.map { it.value })

    override suspend fun setFavourite(song: SongId, favourite: Boolean) {
        if (favourite) {
            dao.addFavourite(FavouriteEntity(song.value, System.currentTimeMillis()))
        } else {
            dao.removeFavourite(song.value)
        }
    }

    private fun List<SongRow>.listed() = map { ListedSong(it.toSong(), it.song.available) }
}
