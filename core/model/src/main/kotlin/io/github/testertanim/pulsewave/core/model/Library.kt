package io.github.testertanim.pulsewave.core.model

data class Album(
    val id: String,
    val title: String,
    /** Null when the files name none, or when they name several. */
    val artist: String?,
    val variousArtists: Boolean,
    val year: Int?,
    val coverUri: String?,
    val songCount: Int,
)

data class Artist(val id: String, val name: String, val songCount: Int)

data class Genre(val name: String, val songCount: Int)

/** Each order runs the way people expect it: A to Z, but newest and largest first. */
enum class SongSort { Title, Artist, Album, DateAdded, Duration }

enum class AlbumSort { Title, Artist, Year, DateAdded }

enum class ArtistSort { Name, SongCount }

enum class GenreSort { Name, SongCount }

/** What a list is ordered by, and whether that is turned around. */
data class Sorting<T : Enum<T>>(val by: T, val reversed: Boolean = false)

/** The order chosen for each library tab. */
data class LibrarySorting(
    val songs: Sorting<SongSort> = Sorting(SongSort.Title),
    val albums: Sorting<AlbumSort> = Sorting(AlbumSort.Title),
    val artists: Sorting<ArtistSort> = Sorting(ArtistSort.Name),
    val genres: Sorting<GenreSort> = Sorting(GenreSort.Name),
)
