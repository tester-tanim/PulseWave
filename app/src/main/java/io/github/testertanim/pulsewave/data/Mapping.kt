package io.github.testertanim.pulsewave.data

import io.github.testertanim.pulsewave.core.database.AlbumRow
import io.github.testertanim.pulsewave.core.database.SongRow
import io.github.testertanim.pulsewave.core.model.Album
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.core.model.SongId

internal fun SongRow.toSong() = Song(
    id = SongId(song.id),
    title = song.title,
    artist = song.artist,
    album = albumTitle,
    durationMs = song.durationMs,
    uri = song.uri,
    coverUri = song.coverUri,
    mimeType = song.format,
    trackNo = song.trackNo,
)

internal fun AlbumRow.toAlbum() = Album(
    id = album.id,
    title = album.title,
    artist = shownArtist,
    variousArtists = shownArtist == null && artistCount > 1,
    year = album.year,
    coverUri = album.coverUri,
    songCount = songCount,
)

internal fun List<SongRow>.toSongs(): List<Song> = map { it.toSong() }
