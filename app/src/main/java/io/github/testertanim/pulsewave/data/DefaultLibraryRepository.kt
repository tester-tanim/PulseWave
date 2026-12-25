package io.github.testertanim.pulsewave.data

import android.util.Log
import io.github.testertanim.pulsewave.core.database.LibraryDao
import io.github.testertanim.pulsewave.core.database.LibraryScanner
import io.github.testertanim.pulsewave.core.database.SongRow
import io.github.testertanim.pulsewave.core.model.MusicSource
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.core.model.SongId
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultLibraryRepository @Inject constructor(
    private val dao: LibraryDao,
    private val scanner: LibraryScanner,
    private val source: MusicSource,
    private val settings: LibrarySettings,
) : LibraryRepository {

    override val songs: Flow<List<Song>> = settings.hiddenFolders
        .flatMapLatest { dao.songs(it.toList()) }
        .map { rows -> rows.map { it.toSong() } }
        .flowOn(Dispatchers.Default)

    override val folders: Flow<List<MusicFolder>> =
        combine(dao.folders(), settings.hiddenFolders) { folders, hidden ->
            folders.map { MusicFolder(it.path, it.songCount, included = it.path !in hidden) }
        }

    override suspend fun scan(): Int {
        val summary = scanner.scan(source)
        Log.i("PulseWave", "Scan: $summary")
        return summary.found
    }

    override suspend fun setFolderIncluded(path: String, included: Boolean) =
        settings.setHidden(path, hidden = !included)

    private fun SongRow.toSong() = Song(
        id = SongId(song.id),
        title = song.title,
        artist = song.artist,
        album = albumTitle,
        durationMs = song.durationMs,
        uri = song.uri,
        coverUri = song.coverUri,
        mimeType = song.format,
    )
}
