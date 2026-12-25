package io.github.testertanim.pulsewave.core.database

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/** A change to the tables needs a new version, a migration and a test of it. */
@Database(
    entities = [
        SongEntity::class,
        AlbumEntity::class,
        ArtistEntity::class,
        SongArtistEntity::class,
        PlayEntity::class,
    ],
    version = 2,
    // Version 2 added play_history.
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class PulseWaveDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao

    companion object {
        fun open(context: Context): PulseWaveDatabase =
            Room.databaseBuilder(context, PulseWaveDatabase::class.java, "pulsewave.db").build()
    }
}
