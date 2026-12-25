package io.github.testertanim.pulsewave.ui

import android.net.Uri
import io.github.testertanim.pulsewave.R
import io.github.testertanim.pulsewave.core.model.SongId

internal object Routes {
    const val HOME = "home"
    const val LIBRARY = "library"
    const val SEARCH = "search"
    const val ALBUM = "album/{album}"
    const val ARTIST = "artist/{artist}"
    const val GENRE = "genre/{genre}"
    const val NOW_PLAYING = "now_playing"
    const val FOLDERS = "folders"
    const val ABOUT = "about"
    const val QUEUE = "queue"
    const val PLAYLIST = "playlist/{playlist}"
    const val FAVOURITES = "favourites"
    const val LYRICS = "lyrics"
    const val LYRICS_SEARCH = "lyrics/{song}"
    const val SETTINGS = "settings"
    const val BATTERY = "battery"
    const val UPDATE = "update"
    const val CRASHES = "crashes"
    const val SOUND = "sound"
    const val BACKUP = "backup"
    const val JELLYFIN = "jellyfin"
    const val LASTFM = "lastfm"
    const val TAGS = "tags/{song}"

    /** The screens that have the mini player under them. */
    val browsing = setOf(HOME, LIBRARY, SEARCH, ALBUM, ARTIST, GENRE, PLAYLIST, FAVOURITES)

    // Names come from file tags, so they may hold "/", "?" or "%".
    fun album(id: String) = "album/${Uri.encode(id)}"
    fun artist(id: String) = "artist/${Uri.encode(id)}"
    fun genre(name: String) = "genre/${Uri.encode(name)}"
    fun playlist(id: Long) = "playlist/$id"
    fun lyricsSearch(song: SongId) = "lyrics/${Uri.encode(song.value)}"
    fun tags(song: SongId) = "tags/${Uri.encode(song.value)}"
}

/** The three places the bar at the bottom leads to. */
internal enum class MainTab(val route: String, val title: Int, val icon: Int) {
    Home(Routes.HOME, R.string.nav_home, R.drawable.ic_home),
    Library(Routes.LIBRARY, R.string.nav_library, R.drawable.ic_library),
    Search(Routes.SEARCH, R.string.nav_search, R.drawable.ic_search),
}
