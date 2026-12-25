package io.github.testertanim.pulsewave.data

import android.net.Uri
import io.github.testertanim.pulsewave.core.database.LibraryDao
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.core.model.SongTags
import io.github.testertanim.pulsewave.source.local.TagEditor
import java.io.File
import java.io.FileNotFoundException
import javax.inject.Inject

/** The details inside song files. */
interface TagRepository {
    /** The address to ask Android's permission for. Throws if the song's file is gone. */
    suspend fun address(id: SongId): Uri

    /** Throws if the file cannot be read. */
    suspend fun read(id: SongId): SongTags

    /** Changes the file, then the library. Throws if the file could not be changed. */
    suspend fun write(id: SongId, tags: SongTags)
}

class DefaultTagRepository @Inject constructor(
    private val dao: LibraryDao,
    private val editor: TagEditor,
    private val library: LibraryRepository,
) : TagRepository {

    override suspend fun address(id: SongId): Uri = Uri.parse(file(id).uri)

    override suspend fun read(id: SongId): SongTags = editor.read(file(id).uri)

    override suspend fun write(id: SongId, tags: SongTags) {
        val file = file(id)
        editor.write(file.uri, File(file.folder, file.fileName).path, tags)
        library.scan()
    }

    private suspend fun file(id: SongId) =
        dao.fileOf(id.value) ?: throw FileNotFoundException("The file of $id is gone")
}
