package io.github.testertanim.pulsewave

import io.github.testertanim.pulsewave.core.model.AlbumSort
import io.github.testertanim.pulsewave.core.model.LibrarySorting
import io.github.testertanim.pulsewave.core.model.ReplayGainMode
import io.github.testertanim.pulsewave.core.model.Sorting
import io.github.testertanim.pulsewave.core.model.Sound
import io.github.testertanim.pulsewave.data.Appearance
import io.github.testertanim.pulsewave.data.BackupFile
import io.github.testertanim.pulsewave.data.BackupTooNew
import io.github.testertanim.pulsewave.data.LyricsStyle
import io.github.testertanim.pulsewave.data.NotABackup
import io.github.testertanim.pulsewave.data.NowPlayingLook
import io.github.testertanim.pulsewave.data.Skin
import io.github.testertanim.pulsewave.data.SavedFavourite
import io.github.testertanim.pulsewave.data.SavedPlay
import io.github.testertanim.pulsewave.data.SavedPlaylist
import io.github.testertanim.pulsewave.data.SavedSettings
import io.github.testertanim.pulsewave.data.SavedSong
import io.github.testertanim.pulsewave.data.ThemeChoice
import io.github.testertanim.pulsewave.data.backupFrom
import io.github.testertanim.pulsewave.data.toText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupFileTest {

    private val sound = Sound(
        equaliserOn = true,
        bands = List(10) { it - 4f },
        bassBoost = 3f,
        replayGain = ReplayGainMode.Album,
        crossfadeSeconds = 5,
    )
    private val sorting = LibrarySorting(albums = Sorting(AlbumSort.Year, reversed = true))

    @Test
    fun comesBackAsItWas() {
        val settings = SavedSettings.of(
            Appearance(ThemeChoice.Dark, wallpaperColours = false),
            checkForUpdates = true,
            hiddenFolders = setOf("/music/রেকর্ড"),
            onlineLyrics = true,
            lyricsStyle = LyricsStyle.Focus,
            look = NowPlayingLook(Skin.Vinyl, coverColours = true),
            sorting = sorting,
            sound = sound,
        )
        val backup = BackupFile(
            songs = listOf(SavedSong("/music", "গান.mp3", 5, "আমার গান", null, 1_000)),
            playlists = listOf(SavedPlaylist("Mine", 1, listOf(0))),
            favourites = listOf(SavedFavourite(0, 2)),
            plays = listOf(SavedPlay(0, 3, 900)),
            settings = settings,
        )

        val read = backupFrom(backup.toText())

        assertEquals(backup.copy(app = read.app, format = read.format), read)
        assertEquals(sorting, read.settings!!.sorting())
        assertEquals(sound, read.settings!!.sound())
        assertEquals(LyricsStyle.Focus, read.settings!!.lyricsStyleChoice())
        assertEquals(NowPlayingLook(Skin.Vinyl, true), read.settings!!.nowPlayingLook())
        assertEquals(ThemeChoice.Dark, read.settings!!.themeChoice())
    }

    @Test
    fun turnsAwayOtherFiles() {
        listOf("", "hello", "[]", "{}", """{"app":"Other","format":1}""").forEach { text ->
            assertThrows(NotABackup::class.java) { backupFrom(text) }
        }
    }

    @Test
    fun turnsAwayALaterFormat() {
        assertThrows(BackupTooNew::class.java) { backupFrom("""{"app":"PulseWave","format":2}""") }
    }

    @Test
    fun replacesChoicesItDoesNotKnow() {
        val settings = SavedSettings(
            theme = "Neon", bands = listOf(99f), crossfadeSeconds = 500, replayGain = "New",
        )
        assertEquals(ThemeChoice.System, settings.themeChoice())
        assertEquals(12f, settings.sound().bands.first())
        assertEquals(10, settings.sound().bands.size)
        assertEquals(12, settings.sound().crossfadeSeconds)
        assertEquals(ReplayGainMode.Off, settings.sound().replayGain)
    }
}
