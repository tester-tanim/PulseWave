package io.github.testertanim.pulsewave.data

import io.github.testertanim.pulsewave.core.model.LibrarySorting
import io.github.testertanim.pulsewave.core.model.Song
import kotlinx.coroutines.flow.Flow

data class MusicFolder(val path: String, val songCount: Int, val included: Boolean)

/** The songs on the device, and the choices that shape the lists. */
interface LibraryRepository {
    /** Songs in the folders that are switched on, in the chosen order. */
    val songs: Flow<List<Song>>

    /** Every folder that holds music. */
    val folders: Flow<List<MusicFolder>>

    /** The order chosen for each library tab. */
    val sorting: Flow<LibrarySorting>

    /** Brings the library up to date and returns how many files there are. */
    suspend fun scan(): Int

    suspend fun setFolderIncluded(path: String, included: Boolean)

    suspend fun setSorting(sorting: LibrarySorting)
}
