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
import io.github.testertanim.pulsewave.core.model.MusicSource
import io.github.testertanim.pulsewave.data.DefaultLibraryRepository
import io.github.testertanim.pulsewave.data.LibraryRepository
import io.github.testertanim.pulsewave.playback.Media3PlayerController
import io.github.testertanim.pulsewave.playback.PlayerController
import io.github.testertanim.pulsewave.source.local.LocalMusicSource
import javax.inject.Singleton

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
}

@Module
@InstallIn(SingletonComponent::class)
interface BindingModule {

    @Binds
    @Singleton
    fun library(implementation: DefaultLibraryRepository): LibraryRepository
}
