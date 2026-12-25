package io.github.testertanim.pulsewave.lyrics

import androidx.annotation.OptIn
import androidx.media3.common.Metadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.metadata.id3.BinaryFrame
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import java.util.Locale

/** The names FLAC and Ogg files use. */
private val VORBIS_KEYS = setOf("LYRICS", "UNSYNCEDLYRICS", "SYNCEDLYRICS")

/**
 * The words a tag holds, or null if it is some other tag. MP3 has an ID3 `USLT` frame,
 * which Media3 leaves unread; its MP4 reader turns `©lyr` into a text frame of the same
 * name; FLAC and Ogg use Vorbis comments.
 */
@OptIn(UnstableApi::class)
internal fun lyricsIn(entry: Metadata.Entry): String? = when (entry) {
    // "ULT" is the same frame in the oldest ID3 version.
    is BinaryFrame -> if (entry.id == "USLT" || entry.id == "ULT") usltText(entry.data) else null
    is TextInformationFrame -> if (entry.id == "USLT") entry.values.firstOrNull() else null
    is VorbisComment -> entry.value.takeIf { entry.key.uppercase(Locale.ROOT) in VORBIS_KEYS }
    else -> null
}

/** An ID3 `USLT` frame: text encoding, language, a description, then the words. */
internal fun usltText(frame: ByteArray): String? {
    if (frame.size < 5) return null
    val charset = when (frame[0].toInt()) {
        0 -> Charsets.ISO_8859_1
        1 -> Charsets.UTF_16
        2 -> Charsets.UTF_16BE
        3 -> Charsets.UTF_8
        else -> return null
    }
    // UTF-16 ends a string with two zero bytes, the others with one.
    val width = if (charset == Charsets.UTF_16 || charset == Charsets.UTF_16BE) 2 else 1
    var end = 4
    while (end + width <= frame.size && !(0 until width).all { frame[end + it].toInt() == 0 }) {
        end += width
    }
    val start = end + width
    if (start >= frame.size) return null
    return String(frame, start, frame.size - start, charset).trimEnd('\u0000')
}
