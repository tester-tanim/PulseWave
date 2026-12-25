package io.github.testertanim.pulsewave.playback

import androidx.media3.common.C
import androidx.media3.common.Metadata
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.StreamMetadata
import androidx.media3.extractor.metadata.id3.InternalFrame
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import io.github.testertanim.pulsewave.core.model.ReplayGain
import io.github.testertanim.pulsewave.core.model.ReplayGainMode
import io.github.testertanim.pulsewave.core.model.Sound
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Test

class SoundProcessorTest {

    private val format = AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT)

    private fun SoundProcessor.play(vararg samples: Int): List<Int> {
        val input = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder())
        samples.forEach { input.putShort(it.toShort()) }
        input.flip()
        queueInput(input)
        val output = getOutput()
        return List(output.remaining() / 2) { output.getShort().toInt() }
    }

    @Test
    fun soundPassesUntouchedWithEverythingOff() {
        val processor = SoundProcessor()
        processor.nextGain = ReplayGain(songDb = -6.0)
        processor.configure(format)
        processor.flush(StreamMetadata.DEFAULT)
        assertEquals(listOf(1, -32768, 32767, 5), processor.play(1, -32768, 32767, 5))
    }

    @Test
    fun theNextSongsGainWaitsForItsFirstSound() {
        val processor = SoundProcessor()
        processor.sound = Sound(replayGain = ReplayGainMode.Song)
        processor.nextGain = ReplayGain(songDb = -20.0)
        processor.configure(format)
        processor.flush(StreamMetadata.DEFAULT)
        assertEquals(listOf(1000, -1000), processor.play(10_000, -10_000))

        // The next song is announced while the end of this one is still coming through.
        processor.nextGain = ReplayGain()
        processor.configure(format)
        assertEquals(listOf(1000, -1000), processor.play(10_000, -10_000))
        processor.flush(StreamMetadata.DEFAULT)
        assertEquals(listOf(10_000, -10_000), processor.play(10_000, -10_000))
    }

    @Test
    fun aChangedChoiceIsHeardAtOnce() {
        val processor = SoundProcessor()
        processor.nextGain = ReplayGain(songDb = -20.0)
        processor.configure(format)
        processor.flush(StreamMetadata.DEFAULT)
        assertEquals(listOf(10_000, 0), processor.play(10_000, 0))
        processor.sound = Sound(replayGain = ReplayGainMode.Song)
        assertEquals(listOf(1000, 0), processor.play(10_000, 0))
    }

    @Test
    fun findsTheValuesOfEveryKindOfFile() {
        val tags = Metadata(
            TextInformationFrame("TXXX", "replaygain_track_gain", listOf("-3 dB")),
            TextInformationFrame("TIT2", null, listOf("A title")),
            InternalFrame("com.apple.iTunes", "replaygain_track_peak", "0.5"),
            VorbisComment("REPLAYGAIN_ALBUM_GAIN", "-4 dB"),
        ).textTags()
        assertEquals(ReplayGain(songDb = -3.0, songPeak = 0.5, albumDb = -4.0), ReplayGain.from(tags))
    }
}
