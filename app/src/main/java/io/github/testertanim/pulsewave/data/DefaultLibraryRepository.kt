package io.github.testertanim.pulsewave.data

import android.util.Log
import io.github.testertanim.pulsewave.core.database.LibraryDao
import io.github.testertanim.pulsewave.core.database.LibraryScanner
import io.github.testertanim.pulsewave.core.model.LibrarySorting
import io.github.testertanim.pulsewave.core.model.MusicSource
import io.github.testertanim.pulsewave.core.model.Song
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultLibraryRepository @Inject constructor(
    private val dao: LibraryDao,
    private val scanner: LibraryScanner,
    private val source: MusicSource,
    private val settings: LibrarySettings,
    private val jellyfin: JellyfinRepository,
) : LibraryRepository {

    override val songs: Flow<List<Song>> =
        combine(
            settings.hiddenFolders,
            settings.sorting.map { it.songs }.distinctUntilChanged(),
            ::Pair,
        )
            .flatMapLatest { (hidden, sorting) ->
                dao.songs(hidden.toList(), sorting.by.name).map { rows ->
                    val songs = rows.toSongs()
                    if (sorting.reversed) songs.asReversed() else songs
                }
            }
            .flowOn(Dispatchers.Default)

    override val folders: Flow<List<MusicFolder>> =
        combine(dao.folders(), settings.hiddenFolders) { folders, hidden ->
            folders.map { MusicFolder(it.path, it.songCount, included = it.path !in hidden) }
        }

    override val sorting: Flow<LibrarySorting> = settings.sorting

    override suspend fun scan(): Int {
        // By itself, so that a slow or broken server is never in the way.
        jellyfin.updateIfDue()
        val summary = scanner.scan(source)
        Log.i("PulseWave", "Scan: $summary")
        return summary.found
    }

    override suspend fun setFolderIncluded(path: String, included: Boolean) =
        settings.setHidden(path, hidden = !included)

    override suspend fun setSorting(sorting: LibrarySorting) = settings.setSorting(sorting)
}
