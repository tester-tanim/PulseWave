package io.github.testertanim.pulsewave.di

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.testertanim.pulsewave.core.database.LibraryDao
import io.github.testertanim.pulsewave.core.database.LibraryScanner
import io.github.testertanim.pulsewave.core.database.PulseWaveDatabase
import io.github.testertanim.pulsewave.core.database.RoomPlayHistory
import io.github.testertanim.pulsewave.core.model.MusicSource
import io.github.testertanim.pulsewave.core.model.PlayHistory
import io.github.testertanim.pulsewave.data.BrowseRepository
import io.github.testertanim.pulsewave.data.DefaultBrowseRepository
import io.github.testertanim.pulsewave.data.DefaultLibraryRepository
import io.github.testertanim.pulsewave.data.LibraryRepository
import io.github.testertanim.pulsewave.playback.Media3PlayerController
import io.github.testertanim.pulsewave.playback.PlayerController
import io.github.testertanim.pulsewave.source.local.LocalMusicSource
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
    @Singleton
    fun scanner(database: PulseWaveDatabase) = LibraryScanner(database)

    @Provides
    fun localSource(@ApplicationContext context: Context): MusicSource =
        LocalMusicSource(context.contentResolver)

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
}
