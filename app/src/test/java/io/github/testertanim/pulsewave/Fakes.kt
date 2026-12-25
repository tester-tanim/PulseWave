package io.github.testertanim.pulsewave

import io.github.testertanim.pulsewave.core.model.Album
import io.github.testertanim.pulsewave.core.model.Artist
import io.github.testertanim.pulsewave.core.model.Genre
import io.github.testertanim.pulsewave.core.model.LibrarySorting
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.data.AlbumContents
import io.github.testertanim.pulsewave.data.ArtistContents
import io.github.testertanim.pulsewave.data.BrowseRepository
import io.github.testertanim.pulsewave.data.LibraryRepository
import io.github.testertanim.pulsewave.data.MusicFolder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

class FakeLibrary : LibraryRepository {
    override val songs = MutableStateFlow(emptyList<Song>())
    override val folders = MutableStateFlow(emptyList<MusicFolder>())
    override val sorting = MutableStateFlow(LibrarySorting())
    var onScan: () -> Int = { 0 }

    override suspend fun scan() = onScan()
    override suspend fun setFolderIncluded(path: String, included: Boolean) = Unit
    override suspend fun setSorting(sorting: LibrarySorting) {
        this.sorting.value = sorting
    }
}

class FakeBrowse : BrowseRepository {
    override val albums = MutableStateFlow(emptyList<Album>())
    override val artists = MutableStateFlow(emptyList<Artist>())
    override val genres = MutableStateFlow(emptyList<Genre>())
    override val recentlyPlayed = MutableStateFlow(emptyList<Song>())
    override val recentlyAdded = MutableStateFlow(emptyList<Song>())
    override val mostPlayed = MutableStateFlow(emptyList<Song>())

    override fun album(id: String): Flow<AlbumContents?> = flowOf(null)
    override fun artist(id: String): Flow<ArtistContents?> = flowOf(null)
    override fun genre(name: String): Flow<List<Song>> = flowOf(emptyList())
}
