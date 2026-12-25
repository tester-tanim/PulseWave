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

/** This table and the ones below were added in version 3. */
@Entity(tableName = "playlist")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
)

@Entity(
    tableName = "playlist_song",
    primaryKeys = ["playlistId", "songId"],
    foreignKeys = [
        ForeignKey(PlaylistEntity::class, ["id"], ["playlistId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class PlaylistSongEntity(val playlistId: Long, val songId: String, val position: Int)

@Entity(tableName = "favourite")
data class FavouriteEntity(@PrimaryKey val songId: String, val addedAt: Long)

@Entity(tableName = "queue_item")
data class QueueItemEntity(
    @PrimaryKey val position: Int,
    val songId: String,
    val isCurrent: Boolean,
    /** How far the current song has got; 0 for the others. */
    val positionMs: Long,
    /** Where the song was before shuffling, or null if the queue is not shuffled. */
    val originalPosition: Int?,
)

/**
 * Lyrics kept in the app, and how far they are moved against the music. Added in version 4.
 * With no text, only the timing is kept, for lyrics that come with the song's file.
 */
@Entity(tableName = "lyrics")
data class LyricsEntity(
    @PrimaryKey val songId: String,
    /** LRC text. */
    val syncedText: String?,
    val plainText: String?,
    /** Positive shows the lines sooner. */
    val offsetMs: Long,
    /** Where the text is from. */
    val provider: String?,
)

/**
 * A play that Last.fm has not been told about yet. Added in version 4. The words are copied,
 * as the song may be renamed or gone by then.
 */
@Entity(tableName = "scrobble")
data class ScrobbleEntity(
    @PrimaryKey val playedAt: Long,
    val title: String,
    val artist: String,
    val album: String?,
    val durationMs: Long,
)

/** Shuffle and repeat. There is only the row with ID 0. */
@Entity(tableName = "queue_modes")
data class QueueModesEntity(@PrimaryKey val id: Int = 0, val shuffle: Boolean, val repeat: String)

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
