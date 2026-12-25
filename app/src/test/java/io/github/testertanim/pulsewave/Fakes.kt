package io.github.testertanim.pulsewave

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.testertanim.pulsewave.core.model.Album
import io.github.testertanim.pulsewave.core.model.Artist
import io.github.testertanim.pulsewave.core.model.Genre
import io.github.testertanim.pulsewave.core.model.LibrarySorting
import io.github.testertanim.pulsewave.core.model.RepeatMode
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.data.AlbumContents
import io.github.testertanim.pulsewave.data.AppSettings
import io.github.testertanim.pulsewave.data.Appearance
import io.github.testertanim.pulsewave.data.ArtistContents
import io.github.testertanim.pulsewave.data.BrowseRepository
import io.github.testertanim.pulsewave.data.LibraryRepository
import io.github.testertanim.pulsewave.data.LyricsStyle
import io.github.testertanim.pulsewave.data.MusicFolder
import io.github.testertanim.pulsewave.data.NowPlayingLook
import io.github.testertanim.pulsewave.data.ThemeChoice
import io.github.testertanim.pulsewave.playback.PlaybackProblem
import io.github.testertanim.pulsewave.playback.PlayerController
import io.github.testertanim.pulsewave.playback.PlayerState
import io.github.testertanim.pulsewave.playback.QueueItem
import io.github.testertanim.pulsewave.playback.SleepRequest
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking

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

class FakePlayer : PlayerController {
    val events = mutableListOf<String>()
    override val state = MutableStateFlow(PlayerState())
    override val queue = MutableStateFlow(emptyList<QueueItem>())
    override val problems = emptyFlow<PlaybackProblem>()
    override val positionMs = 0L
    override fun connect() = Unit
    override fun disconnect() = Unit
    override fun play(songs: List<Song>, startIndex: Int) = Unit
    override fun togglePlayPause() = Unit
    override fun next() = Unit
    override fun previous() = Unit
    override fun seekTo(positionMs: Long) = Unit
    override fun playNext(songs: List<Song>) {
        events += "next ${songs.size}"
    }
    override fun addToQueue(songs: List<Song>) {
        events += "queue ${songs.size}"
    }
    override fun playFromQueue(key: Long) = Unit
    override fun moveInQueue(key: Long, toIndex: Int) = Unit
    override fun removeFromQueue(key: Long) = Unit
    override fun setShuffle(on: Boolean) = Unit
    override fun setRepeat(mode: RepeatMode) = Unit
    override fun setSpeed(speed: Float) = Unit
    override fun setSleep(request: SleepRequest?) = Unit
}

class FakeSettings(automatic: Boolean = false, var last: Long = 0) : AppSettings {
    override val appearance = MutableStateFlow(Appearance())
    override val checkForUpdates = MutableStateFlow(automatic)
    override val onlineLyrics = MutableStateFlow(false)
    override val lyricsStyle = MutableStateFlow(LyricsStyle.List)
    override val nowPlayingLook = MutableStateFlow(NowPlayingLook())
    override val androidAuto = MutableStateFlow(true)
    override suspend fun setNowPlayingLook(look: NowPlayingLook) {
        nowPlayingLook.value = look
    }
    override suspend fun setAndroidAuto(on: Boolean) {
        androidAuto.value = on
    }
    override suspend fun setTheme(theme: ThemeChoice) = Unit
    override suspend fun setWallpaperColours(on: Boolean) = Unit
    override suspend fun setCheckForUpdates(on: Boolean) {
        checkForUpdates.value = on
    }
    override suspend fun setOnlineLyrics(on: Boolean) {
        onlineLyrics.value = on
    }
    override suspend fun setLyricsStyle(style: LyricsStyle) {
        lyricsStyle.value = style
    }
    override suspend fun lastUpdateCheckMs() = last
    override suspend fun setLastUpdateCheckMs(time: Long) {
        last = time
    }
}

/**
 * Stops the view models and waits for their work to end, also on other threads. Without
 * this it could come back to the main dispatcher after the test has taken it away.
 */
fun stopAll(models: List<ViewModel>) = runBlocking {
    models.forEach { it.viewModelScope.coroutineContext.job.cancelAndJoin() }
}
