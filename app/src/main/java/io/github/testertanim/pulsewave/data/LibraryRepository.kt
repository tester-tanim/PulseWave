package io.github.testertanim.pulsewave.data

import io.github.testertanim.pulsewave.core.model.Song
import kotlinx.coroutines.flow.Flow

data class MusicFolder(val path: String, val songCount: Int, val included: Boolean)

/** The only way screens get at songs. */
interface LibraryRepository {
    /** Songs in the folders that are switched on, in title order. */
    val songs: Flow<List<Song>>

    /** Every folder that holds music. */
    val folders: Flow<List<MusicFolder>>

    /** Brings the library up to date and returns how many files there are. */
    suspend fun scan(): Int

    suspend fun setFolderIncluded(path: String, included: Boolean)
}
