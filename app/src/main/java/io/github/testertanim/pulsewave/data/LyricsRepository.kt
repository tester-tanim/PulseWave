package io.github.testertanim.pulsewave.data

import io.github.testertanim.pulsewave.core.database.LibraryDao
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.lyrics.Lyrics
import io.github.testertanim.pulsewave.lyrics.LyricsFinder
import javax.inject.Inject

interface LyricsRepository {
    /** Null when the song has no words. Throws if they cannot be read. */
    suspend fun lyrics(id: SongId): Lyrics?
}

class DefaultLyricsRepository @Inject constructor(
    private val library: LibraryDao,
    private val finder: LyricsFinder,
) : LyricsRepository {

    override suspend fun lyrics(id: SongId): Lyrics? {
        val file = library.fileOf(id.value) ?: return null
        return finder.find(file.uri, file.folder, file.fileName)
    }
}
