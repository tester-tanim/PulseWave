package io.github.testertanim.pulsewave.playback

import io.github.testertanim.pulsewave.core.model.EQUALISER_BANDS
import io.github.testertanim.pulsewave.core.model.Sound
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val RATE = 48_000

class SoundEngineTest {

    /** How much louder a quiet tone comes out, in decibels. */
    private fun gainAt(hertz: Double, sound: Sound, gain: Double = 1.0, rate: Int = RATE): Double {
        val engine = SoundEngine(rate, 1).apply { set(sound, gain) }
        val frame = DoubleArray(1)
        var loudest = 0.0
        for (index in 0 until rate * 2) {
            frame[0] = 0.01 * sin(2 * PI * hertz * index / rate)
            engine.process(frame)
            // The second half, once the filters have settled.
            if (index > rate) loudest = maxOf(loudest, abs(frame[0]))
        }
        return 20 * log10(loudest / 0.01)
    }

    private fun equaliser(vararg bands: Pair<Int, Float>) = Sound(
        equaliserOn = true,
        bands = EQUALISER_BANDS.map { bands.toMap()[it] ?: 0f },
    )

    @Test
    fun aBandLiftsItsOwnFrequencyAndLeavesFarOnesAlone() {
        val sound = equaliser(1_000 to 6f)
        assertEquals(6.0, gainAt(1_000.0, sound), 0.1)
        assertEquals(0.0, gainAt(62.0, sound), 0.1)
        assertEquals(0.0, gainAt(12_000.0, sound), 0.2)
    }

    @Test
    fun aBandCanBeTurnedDown() {
        assertEquals(-12.0, gainAt(125.0, equaliser(125 to -12f)), 0.1)
    }

    @Test
    fun bassBoostLiftsOnlyTheBass() {
        val sound = Sound(bassBoost = 9f)
        assertEquals(9.0, gainAt(25.0, sound), 0.4)
        assertEquals(0.0, gainAt(2_000.0, sound), 0.1)
    }

    @Test
    fun theVolumeFactorAppliesToEverything() {
        assertEquals(-6.02, gainAt(440.0, Sound(), gain = 0.5), 0.01)
    }

    @Test
    fun nothingToDoMeansIdle() {
        val engine = SoundEngine(RATE, 2)
        engine.set(Sound(), 1.0)
        assertTrue(engine.isIdle)
        engine.set(equaliser(62 to 3f).copy(equaliserOn = false), 1.0)
        assertTrue(engine.isIdle)
        engine.set(equaliser(62 to 3f), 1.0)
        assertFalse(engine.isIdle)
    }

    @Test
    fun loudSoundIsHeldBelowFullScale() {
        val engine = SoundEngine(RATE, 2)
        engine.set(equaliser(62 to 12f, 125 to 12f).copy(bassBoost = 12f), 1.0)
        val frame = DoubleArray(2)
        for (index in 0 until RATE) {
            val sample = sin(2 * PI * 80 * index / RATE)
            frame[0] = sample
            frame[1] = sample / 2
            engine.process(frame)
            assertTrue(abs(frame[0]) <= 1.0)
            // Both sides are turned down alike.
            assertEquals(frame[0] / 2, frame[1], 0.000001)
        }
    }

    @Test
    fun bandsAboveWhatTheFileHoldsAreLeftOut() {
        // 16 kHz does not exist at this rate; the filter would turn unstable.
        assertEquals(0.0, gainAt(1_000.0, equaliser(16_000 to 12f), rate = 22_050), 0.1)
    }

    @Test
    fun changingTheStrengthDoesNotJump() {
        val engine = SoundEngine(RATE, 1).apply { set(equaliser(62 to 6f), 1.0) }
        val frame = DoubleArray(1)
        var last = 0.0
        for (index in 0 until RATE) {
            if (index == RATE / 2) engine.set(equaliser(62 to 7f), 1.0)
            frame[0] = 0.1 * sin(2 * PI * 62 * index / RATE)
            engine.process(frame)
            assertTrue(abs(frame[0] - last) < 0.01)
            last = frame[0]
        }
    }
}
