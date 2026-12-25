package io.github.testertanim.pulsewave.core.model

/** Somewhere songs come from. Every source implements this. */
interface MusicSource {
    /** The prefix of this source's song IDs. */
    val name: String

    /** A cheap listing of every file there is now. Throws if the source cannot be read. */
    suspend fun files(): List<FileStamp>

    /** Reads the given files. Ones that vanished in the meantime are left out. */
    suspend fun read(sourceIds: List<String>): List<ScannedSong>
}
