package io.github.testertanim.pulsewave.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ReplayGainTest {

    @Test
    fun readsTheUsualTags() {
        val gain = ReplayGain.from(
            mapOf(
                "REPLAYGAIN_TRACK_GAIN" to "-6.02 dB",
                "replaygain_track_peak" to "0.988",
                "replaygain_album_gain" to "+3,5",
            ),
        )
        assertEquals(ReplayGain(songDb = -6.02, songPeak = 0.988, albumDb = 3.5), gain)
    }

    @Test
    fun readsOpusTags() {
        val gain = ReplayGain.from(mapOf("R128_TRACK_GAIN" to "-1536"))
        assertEquals(-1.0, gain.songDb!!, 0.0001)
    }

    @Test
    fun ignoresNonsense() {
        val gain = ReplayGain.from(
            mapOf(
                "replaygain_track_gain" to "loud",
                "replaygain_album_gain" to "900 dB",
                "replaygain_track_peak" to "NaN",
            ),
        )
        assertEquals(ReplayGain(), gain)
        assertEquals(1.0, gain.factor(ReplayGainMode.Song), 0.0)
    }

    @Test
    fun turnsDecibelsIntoAFactor() {
        val gain = ReplayGain(songDb = -20.0, albumDb = -6.0206)
        assertEquals(0.1, gain.factor(ReplayGainMode.Song), 0.0001)
        assertEquals(0.5, gain.factor(ReplayGainMode.Album), 0.0001)
        assertEquals(1.0, gain.factor(ReplayGainMode.Off), 0.0)
    }

    @Test
    fun usesTheOtherValueWhenOneIsMissing() {
        assertEquals(0.1, ReplayGain(songDb = -20.0).factor(ReplayGainMode.Album), 0.0001)
        assertEquals(0.1, ReplayGain(albumDb = -20.0).factor(ReplayGainMode.Song), 0.0001)
    }

    @Test
    fun doesNotPushTheLoudestMomentPastFullScale() {
        val gain = ReplayGain(songDb = 12.0, songPeak = 0.8)
        assertEquals(1.25, gain.factor(ReplayGainMode.Song), 0.0001)
    }
}
