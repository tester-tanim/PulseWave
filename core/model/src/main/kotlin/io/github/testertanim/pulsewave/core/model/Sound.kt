package io.github.testertanim.pulsewave.core.model

/** The middle of each equaliser band, in hertz: one octave apart. */
val EQUALISER_BANDS = listOf(31, 62, 125, 250, 500, 1_000, 2_000, 4_000, 8_000, 16_000)

/** The furthest a band can be turned up or down, in decibels. */
const val LARGEST_BAND_DB = 12f

/** The strongest bass boost, in decibels. */
const val LARGEST_BASS_DB = 12f

const val LONGEST_CROSSFADE_SECONDS = 12

/** Which of a file's loudness values evens out the volume. */
enum class ReplayGainMode { Off, Song, Album }

/** The listener's choices about the sound. */
data class Sound(
    val equaliserOn: Boolean = false,
    /** Decibels for each of the [EQUALISER_BANDS]. */
    val bands: List<Float> = List(EQUALISER_BANDS.size) { 0f },
    /** Decibels. 0 is off. */
    val bassBoost: Float = 0f,
    val replayGain: ReplayGainMode = ReplayGainMode.Off,
    /** 0 is off. */
    val crossfadeSeconds: Int = 0,
) {
    /** The same, with everything brought within what the app offers. */
    fun withinLimits() = copy(
        bands = List(EQUALISER_BANDS.size) { band ->
            (bands.getOrNull(band) ?: 0f).orZero().coerceIn(-LARGEST_BAND_DB, LARGEST_BAND_DB)
        },
        bassBoost = bassBoost.orZero().coerceIn(0f, LARGEST_BASS_DB),
        crossfadeSeconds = crossfadeSeconds.coerceIn(0, LONGEST_CROSSFADE_SECONDS),
    )

    private fun Float.orZero() = if (isFinite()) this else 0f
}
