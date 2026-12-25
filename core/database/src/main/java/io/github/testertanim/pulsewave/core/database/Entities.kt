package io.github.testertanim.pulsewave.core.database

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "song", indices = [Index("source", "sourceId"), Index("albumId"), Index("folder")])
data class SongEntity(
    @PrimaryKey val id: String,
    val source: String,
    val sourceId: String,
    val stamp: String,
    val title: String,
    /** The artists as shown in a list. The artists themselves are in `song_artist`. */
    val artist: String?,
    val albumId: String?,
    val genre: String?,
    val trackNo: Int?,
    val discNo: Int?,
    val durationMs: Long,
    val uri: String,
    val coverUri: String?,
    val format: String?,
    val dateAdded: Long,
    /** False while the file is gone. The row stays, so playlists survive. */
    val available: Boolean,
    val folder: String,
    val fileName: String,
    val sizeBytes: Long,
)

@Entity(tableName = "album")
data class AlbumEntity(
    @PrimaryKey val id: String,
    val title: String,
    val albumArtist: String?,
    val year: Int?,
    val coverUri: String?,
)

@Entity(tableName = "artist")
data class ArtistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val imageUri: String?,
)

@Entity(
    tableName = "song_artist",
    primaryKeys = ["songId", "artistId"],
    foreignKeys = [
        ForeignKey(SongEntity::class, ["id"], ["songId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(ArtistEntity::class, ["id"], ["artistId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("artistId")],
)
data class SongArtistEntity(val songId: String, val artistId: String, val position: Int)

/** One play. Added in version 2. */
@Entity(tableName = "play_history", primaryKeys = ["songId", "playedAt"])
data class PlayEntity(val songId: String, val playedAt: Long, val listenedMs: Long)

data class SongRow(@Embedded val song: SongEntity, val albumTitle: String?)

data class AlbumRow(
    @Embedded val album: AlbumEntity,
    val songCount: Int,
    /** When the newest of its songs was added. */
    val newest: Long,
    /** How many different artists lead its songs. */
    val artistCount: Int,
    /** The album artist, or else the one artist who leads every song. */
    val shownArtist: String?,
)

data class ArtistRow(@Embedded val artist: ArtistEntity, val songCount: Int)

data class GenreCount(val name: String, val songCount: Int)

data class FolderCount(val path: String, val songCount: Int)

/** The part of a song that a scan compares. */
data class KnownRow(
    val id: String,
    val sourceId: String,
    val stamp: String,
    val available: Boolean,
    val folder: String,
    val fileName: String,
    val sizeBytes: Long,
    val dateAdded: Long,
)
