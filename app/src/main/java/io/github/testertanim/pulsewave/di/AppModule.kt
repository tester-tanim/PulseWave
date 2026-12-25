package io.github.testertanim.pulsewave.di

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.testertanim.pulsewave.BuildConfig
import io.github.testertanim.pulsewave.core.database.BackupDao
import io.github.testertanim.pulsewave.core.database.LibraryDao
import io.github.testertanim.pulsewave.core.database.LibraryScanner
import io.github.testertanim.pulsewave.core.database.PlaylistDao
import io.github.testertanim.pulsewave.core.database.PulseWaveDatabase
import io.github.testertanim.pulsewave.core.database.QueueDao
import io.github.testertanim.pulsewave.core.database.RoomPlayHistory
import io.github.testertanim.pulsewave.core.database.RoomQueueStore
import io.github.testertanim.pulsewave.core.model.MusicSource
import io.github.testertanim.pulsewave.crash.CrashLog
import io.github.testertanim.pulsewave.data.AppSettings
import io.github.testertanim.pulsewave.core.model.PlayHistory
import io.github.testertanim.pulsewave.core.model.QueueStore
import io.github.testertanim.pulsewave.data.BackupRepository
import io.github.testertanim.pulsewave.data.BrowseRepository
import io.github.testertanim.pulsewave.data.DefaultBackupRepository
import io.github.testertanim.pulsewave.data.DefaultBrowseRepository
import io.github.testertanim.pulsewave.data.DefaultLibraryRepository
import io.github.testertanim.pulsewave.data.DefaultLyricsRepository
import io.github.testertanim.pulsewave.data.DefaultPlaylistRepository
import io.github.testertanim.pulsewave.data.DefaultTagRepository
import io.github.testertanim.pulsewave.data.LibraryRepository
import io.github.testertanim.pulsewave.data.LyricsRepository
import io.github.testertanim.pulsewave.data.PlaylistRepository
import io.github.testertanim.pulsewave.data.StoredAppSettings
import io.github.testertanim.pulsewave.data.TagRepository
import io.github.testertanim.pulsewave.lyrics.LyricsFinder
import io.github.testertanim.pulsewave.playback.Media3PlayerController
import io.github.testertanim.pulsewave.playback.NowPlayingDisplay
import io.github.testertanim.pulsewave.playback.PlayerController
import io.github.testertanim.pulsewave.playback.SoundSettings
import io.github.testertanim.pulsewave.playback.StoredSoundSettings
import io.github.testertanim.pulsewave.source.local.LocalMusicSource
import io.github.testertanim.pulsewave.source.local.TagEditor
import io.github.testertanim.pulsewave.update.GitHubUpdater
import io.github.testertanim.pulsewave.update.Updater
import io.github.testertanim.pulsewave.widget.WidgetDisplay
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): PulseWaveDatabase =
        PulseWaveDatabase.open(context)

    @Provides
    fun libraryDao(database: PulseWaveDatabase): LibraryDao = database.libraryDao()

    @Provides
    fun playlistDao(database: PulseWaveDatabase): PlaylistDao = database.playlistDao()

    @Provides
    fun queueDao(database: PulseWaveDatabase): QueueDao = database.queueDao()

    @Provides
    fun backupDao(database: PulseWaveDatabase): BackupDao = database.backupDao()

    @Provides
    @Singleton
    fun tagEditor(@ApplicationContext context: Context) = TagEditor(context)

    @Provides
    @Singleton
    fun queueStore(dao: QueueDao): QueueStore =
        RoomQueueStore(dao, CoroutineScope(SupervisorJob() + Dispatchers.IO))

    @Provides
    @Singleton
    fun scanner(database: PulseWaveDatabase) = LibraryScanner(database)

    @Provides
    fun localSource(@ApplicationContext context: Context): MusicSource =
        LocalMusicSource(context.contentResolver)

    @Provides
    @Singleton
    fun crashLog(@ApplicationContext context: Context) = CrashLog.of(context)

    @Provides
    @Singleton
    fun updater(@ApplicationContext context: Context): Updater =
        GitHubUpdater(context, BuildConfig.VERSION_NAME)

    @Provides
    @Singleton
    fun lyricsFinder(@ApplicationContext context: Context) = LyricsFinder(context)

    @Provides
    @Singleton
    fun player(@ApplicationContext context: Context): PlayerController =
        Media3PlayerController(context)

    @Provides
    @Singleton
    fun playHistory(dao: LibraryDao): PlayHistory =
        // Lives as long as the app, so a write outlasts the service that asked for it.
        RoomPlayHistory(dao, CoroutineScope(SupervisorJob() + Dispatchers.IO))
}

@Module
@InstallIn(SingletonComponent::class)
interface BindingModule {

    @Binds
    @Singleton
    fun library(implementation: DefaultLibraryRepository): LibraryRepository

    @Binds
    @Singleton
    fun browse(implementation: DefaultBrowseRepository): BrowseRepository

    @Binds
    @Singleton
    fun playlists(implementation: DefaultPlaylistRepository): PlaylistRepository

    @Binds
    @Singleton
    fun lyrics(implementation: DefaultLyricsRepository): LyricsRepository

    @Binds
    @Singleton
    fun appSettings(implementation: StoredAppSettings): AppSettings

    @Binds
    @Singleton
    fun soundSettings(implementation: StoredSoundSettings): SoundSettings

    @Binds
    @Singleton
    fun display(implementation: WidgetDisplay): NowPlayingDisplay

    @Binds
    @Singleton
    fun tags(implementation: DefaultTagRepository): TagRepository

    @Binds
    @Singleton
    fun backup(implementation: DefaultBackupRepository): BackupRepository
}
