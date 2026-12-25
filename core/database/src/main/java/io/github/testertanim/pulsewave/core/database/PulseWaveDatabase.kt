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
        PlaylistEntity::class,
        PlaylistSongEntity::class,
        FavouriteEntity::class,
        QueueItemEntity::class,
        QueueModesEntity::class,
        LyricsEntity::class,
        ScrobbleEntity::class,
    ],
    version = 4,
    // Version 2 added play_history. Version 3 added playlists, favourites and the queue.
    // Version 4 added lyrics and scrobble.
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
    ],
)
abstract class PulseWaveDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao

    abstract fun playlistDao(): PlaylistDao

    abstract fun queueDao(): QueueDao

    abstract fun backupDao(): BackupDao

    abstract fun lyricsDao(): LyricsDao

    abstract fun scrobbleDao(): ScrobbleDao

    companion object {
        fun open(context: Context): PulseWaveDatabase =
            Room.databaseBuilder(context, PulseWaveDatabase::class.java, "pulsewave.db").build()
    }
}
