package io.github.testertanim.pulsewave.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Metadata
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import androidx.media3.extractor.metadata.id3.InternalFrame
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import io.github.testertanim.pulsewave.core.model.ReplayGain
import io.github.testertanim.pulsewave.core.model.Sound
import java.nio.ByteBuffer
import kotlin.math.roundToInt

private const val FULL_SCALE = 32_768.0

/**
 * Puts the listener's [Sound] on what a player plays. The other calls come from the
 * player's own thread; [sound] may be set from any.
 */
@OptIn(UnstableApi::class)
internal class SoundProcessor : BaseAudioProcessor() {

    @Volatile
    var sound = Sound()

    /** The loudness values of the song that is about to reach this processor. */
    var nextGain = ReplayGain()

    private var gain = ReplayGain()
    private var engine: SoundEngine? = null
    private var engineFormat: AudioProcessor.AudioFormat? = null
    private var frame = DoubleArray(0)
    private var applied: Sound? = null

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    /** Called when the song before has gone through completely, and after a jump. */
    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        gain = nextGain
        applied = null
        val format = inputAudioFormat
        if (format == AudioProcessor.AudioFormat.NOT_SET || format == engineFormat) {
            // The same filters carry on, so songs that belong together join without a click.
            return
        }
        engine = SoundEngine(format.sampleRate, format.channelCount)
        engineFormat = format
        frame = DoubleArray(format.channelCount)
    }

    override fun onReset() {
        engine = null
        engineFormat = null
        applied = null
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val output = replaceOutputBuffer(inputBuffer.remaining())
        val engine = checkNotNull(engine)
        val wanted = sound
        if (wanted !== applied) {
            engine.set(wanted, gain.factor(wanted.replayGain))
            applied = wanted
        }
        if (engine.isIdle) {
            output.put(inputBuffer)
        } else {
            while (inputBuffer.hasRemaining()) {
                for (channel in frame.indices) frame[channel] = inputBuffer.getShort() / FULL_SCALE
                engine.process(frame)
                for (sample in frame) {
                    val value = (sample * FULL_SCALE).roundToInt()
                    output.putShort(
                        value.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort(),
                    )
                }
            }
        }
        output.flip()
    }
}

/** Builds players whose sound goes through [processor]. */
@OptIn(UnstableApi::class)
internal class SoundRenderersFactory(
    context: Context,
    private val processor: SoundProcessor,
) : DefaultRenderersFactory(context) {

    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioOutputPlaybackParams: Boolean,
    ): AudioSink = TagReadingSink(
        DefaultAudioSink.Builder(context)
            .setAudioProcessors(arrayOf(processor))
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
            .build(),
        processor,
    )
}

/** Hands each song's loudness values to [processor] in time for its first sound. */
@OptIn(UnstableApi::class)
private class TagReadingSink(
    sink: AudioSink,
    private val processor: SoundProcessor,
) : ForwardingAudioSink(sink) {

    override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) {
        processor.nextGain = ReplayGain.from(inputFormat.metadata?.textTags().orEmpty())
        super.configure(inputFormat, specifiedBufferSize, outputChannels)
    }
}

/** The free-form tags of a file: MP3, MP4, and FLAC or Ogg each keep them their own way. */
@OptIn(UnstableApi::class)
internal fun Metadata.textTags(): Map<String, String> = buildMap {
    for (index in 0 until length()) {
        when (val entry = this@textTags[index]) {
            is TextInformationFrame ->
                entry.description?.let { name -> entry.values.firstOrNull()?.let { put(name, it) } }
            is InternalFrame -> put(entry.description, entry.text)
            is VorbisComment -> put(entry.key, entry.value)
        }
    }
}
