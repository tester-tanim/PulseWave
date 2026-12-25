package io.github.testertanim.pulsewave.core.model

import java.util.Locale
import kotlin.math.pow

/** Opus files aim 5 dB lower than ReplayGain does. */
private const val OPUS_OFFSET_DB = 5.0

/** Values beyond this are mistakes, and could be very loud. */
private const val LARGEST_GAIN_DB = 24.0

/** The loudness values stored in a song file. Each is null when the file has none. */
data class ReplayGain(
    val songDb: Double? = null,
    val songPeak: Double? = null,
    val albumDb: Double? = null,
    val albumPeak: Double? = null,
) {
    /**
     * What to multiply the sound by. The other value stands in for a missing one. A gain
     * that would push the loudest moment past full scale is held back.
     */
    fun factor(mode: ReplayGainMode): Double {
        val bySong = songDb to songPeak
        val byAlbum = albumDb to albumPeak
        val order = when (mode) {
            ReplayGainMode.Off -> return 1.0
            ReplayGainMode.Song -> listOf(bySong, byAlbum)
            ReplayGainMode.Album -> listOf(byAlbum, bySong)
        }
        val (gain, peak) = order.firstOrNull { it.first != null } ?: return 1.0
        val factor = 10.0.pow(checkNotNull(gain) / 20)
        return if (peak != null && peak > 0) minOf(factor, maxOf(1 / peak, 0.0)) else factor
    }

    companion object {
        /** Reads the tags of a file. The names may be in capitals or not. */
        fun from(tags: Map<String, String>): ReplayGain {
            val byName = tags.mapKeys { it.key.lowercase(Locale.ROOT) }
            fun gain(kind: String) = byName["replaygain_${kind}_gain"]?.let(::decibels)
                ?: byName["r128_${kind}_gain"]?.trim()?.toIntOrNull()
                    ?.let { (it / 256.0 + OPUS_OFFSET_DB).takeIf(::isSensible) }
            fun peak(kind: String) = byName["replaygain_${kind}_peak"]?.let(::number)
                ?.takeIf { it > 0 }
            return ReplayGain(gain("track"), peak("track"), gain("album"), peak("album"))
        }

        /** Reads `-6.48 dB`, also with a decimal comma or without the unit. */
        private fun decibels(text: String): Double? =
            number(text.trim().lowercase(Locale.ROOT).removeSuffix("db"))?.takeIf(::isSensible)

        private fun number(text: String): Double? =
            text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

        private fun isSensible(db: Double) = db in -LARGEST_GAIN_DB..LARGEST_GAIN_DB
    }
}
