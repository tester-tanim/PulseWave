package io.github.testertanim.pulsewave.playback

import io.github.testertanim.pulsewave.core.model.EQUALISER_BANDS
import io.github.testertanim.pulsewave.core.model.Sound
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** How narrow each band is. This value makes neighbours one octave apart meet evenly. */
private const val BAND_Q = 1.41

/** Bass boost lifts everything below about this many hertz. */
private const val BASS_HZ = 90.0

/** A filter needs its frequency to be clearly below half the sample rate. */
private const val HIGHEST_SHARE_OF_RATE = 0.45

/** How long the limiter takes to let go after a loud moment. */
private const val RELEASE_SECONDS = 0.2

/**
 * The equaliser, bass boost and volume levelling for one stream of sound, and a limiter
 * that keeps the result from clipping. Samples run from -1 to 1. Not thread safe.
 */
internal class SoundEngine(private val sampleRate: Int, private val channels: Int) {

    private var filters = emptyList<Filter>()
    private var gain = 1.0

    /** The loudest recent level, which sinks slowly. */
    private var level = 0.0
    private val release = exp(-1 / (RELEASE_SECONDS * sampleRate))

    /** True when the sound would come out as it went in. */
    var isIdle = true
        private set

    /** [gain] is the factor for levelling the volume. Can be called while playing. */
    fun set(sound: Sound, gain: Double) {
        val wanted = buildList {
            if (sound.equaliserOn) {
                EQUALISER_BANDS.zip(sound.bands).forEach { (hertz, db) ->
                    if (db != 0f) add(Shape(hertz.toDouble(), db.toDouble(), shelf = false))
                }
            }
            if (sound.bassBoost > 0) add(Shape(BASS_HZ, sound.bassBoost.toDouble(), shelf = true))
        }.filter { it.hertz < sampleRate * HIGHEST_SHARE_OF_RATE }
        // A filter that only changes strength carries on from where it was, without a click.
        val old = filters.associateBy { it.shape.hertz to it.shape.shelf }
        filters = wanted.map { shape ->
            val filter = old[shape.hertz to shape.shelf] ?: Filter(shape, channels)
            filter.also { it.tune(shape, sampleRate) }
        }
        this.gain = gain
        isIdle = filters.isEmpty() && gain == 1.0
        if (isIdle) level = 0.0
    }

    /** Changes one sample of every channel, in place. */
    fun process(frame: DoubleArray) {
        var loudest = 0.0
        for (channel in 0 until channels) {
            var sample = frame[channel] * gain
            for (index in filters.indices) sample = filters[index].process(sample, channel)
            frame[channel] = sample
            loudest = maxOf(loudest, abs(sample))
        }
        level = maxOf(loudest, level * release)
        // All channels are turned down together, so the sound does not move sideways.
        if (level > 1) for (channel in 0 until channels) frame[channel] /= level
    }
}

/** What a filter should do: lift or lower the sound around, or below, a frequency. */
private data class Shape(val hertz: Double, val db: Double, val shelf: Boolean)

/** A second-order filter, after the formulas in the W3C note "Audio EQ Cookbook". */
private class Filter(var shape: Shape, channels: Int) {
    private var b0 = 1.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0
    private val first = DoubleArray(channels)
    private val second = DoubleArray(channels)

    fun tune(shape: Shape, sampleRate: Int) {
        this.shape = shape
        val a = 10.0.pow(shape.db / 40)
        val w = 2 * PI * shape.hertz / sampleRate
        val cosine = cos(w)
        if (shape.shelf) {
            val alpha = sin(w) / 2 * sqrt(2.0)
            val root = 2 * sqrt(a) * alpha
            set(
                b0 = a * ((a + 1) - (a - 1) * cosine + root),
                b1 = 2 * a * ((a - 1) - (a + 1) * cosine),
                b2 = a * ((a + 1) - (a - 1) * cosine - root),
                a0 = (a + 1) + (a - 1) * cosine + root,
                a1 = -2 * ((a - 1) + (a + 1) * cosine),
                a2 = (a + 1) + (a - 1) * cosine - root,
            )
        } else {
            val alpha = sin(w) / (2 * BAND_Q)
            set(
                b0 = 1 + alpha * a,
                b1 = -2 * cosine,
                b2 = 1 - alpha * a,
                a0 = 1 + alpha / a,
                a1 = -2 * cosine,
                a2 = 1 - alpha / a,
            )
        }
    }

    private fun set(b0: Double, b1: Double, b2: Double, a0: Double, a1: Double, a2: Double) {
        this.b0 = b0 / a0
        this.b1 = b1 / a0
        this.b2 = b2 / a0
        this.a1 = a1 / a0
        this.a2 = a2 / a0
    }

    fun process(input: Double, channel: Int): Double {
        val output = b0 * input + first[channel]
        first[channel] = b1 * input - a1 * output + second[channel]
        second[channel] = b2 * input - a2 * output
        return output
    }
}
