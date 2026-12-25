package io.github.testertanim.pulsewave.core.model

/** A song ID that carries its source, for example `local:42`. */
@JvmInline
value class SongId(val value: String) {
    init {
        require(value.indexOf(':') in 1 until value.lastIndex) { "Not a song ID: $value" }
    }

    val source: String get() = value.substringBefore(':')
    val sourceId: String get() = value.substringAfter(':')

    companion object {
        fun of(source: String, sourceId: String) = SongId("$source:$sourceId")
    }
}

data class Song(
    val id: SongId,
    val title: String,
    /** Null when the file does not say. */
    val artist: String?,
    val album: String?,
    val durationMs: Long,
    val uri: String,
    val coverUri: String?,
    /** The file type, such as `audio/mpeg`, when the source knows it. */
    val mimeType: String? = null,
    /** The number on the album, when the file says. */
    val trackNo: Int? = null,
)
