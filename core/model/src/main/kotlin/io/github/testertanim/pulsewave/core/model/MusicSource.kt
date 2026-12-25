package io.github.testertanim.pulsewave.core.model

/** Somewhere songs come from. Every source implements this. */
interface MusicSource {
    /** The prefix of this source's song IDs. */
    val name: String

    /** Every song the source offers. Throws if the source cannot be read. */
    suspend fun songs(): List<Song>
}
