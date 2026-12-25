package io.github.testertanim.pulsewave.lyrics

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset

/** `[01:02.50]`, also written with a colon before the fraction, or with no fraction. */
private val TIME_TAG = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")

/** The word-by-word times of "enhanced" files, which are not used. */
private val WORD_TAG = Regex("""<\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?>""")

/** Facts about the file, not words to show. Anything else in brackets is kept. */
private val INFO_TAG = Regex(
    """\[(ar|ti|al|au|by|offset|length|re|ve|tool|la|#):(.*)]""",
    RegexOption.IGNORE_CASE,
)

/** Reads LRC text, or plain words if it has no times. Null if there is nothing to show. */
fun parseLyrics(text: String): Lyrics? {
    val timed = mutableListOf<LyricLine>()
    val plain = mutableListOf<String>()
    var offsetMs = 0L
    text.removePrefix("\uFEFF").lineSequence().forEach { raw ->
        var rest = raw.trim()
        val times = mutableListOf<Long>()
        // A line sung more than once carries several times.
        while (true) {
            val tag = TIME_TAG.matchAt(rest, 0) ?: break
            times += tag.millis()
            rest = rest.substring(tag.range.last + 1).trimStart()
        }
        if (times.isNotEmpty()) {
            val words = rest.replace(WORD_TAG, "").trim()
            times.forEach { timed += LyricLine(it, words) }
            return@forEach
        }
        val info = INFO_TAG.matchEntire(rest)
        if (info == null) {
            plain += rest
        } else if (info.groupValues[1].equals("offset", ignoreCase = true)) {
            offsetMs = info.groupValues[2].trim().toLongOrNull() ?: 0
        }
    }
    if (timed.any { it.text.isNotEmpty() }) {
        // By the LRC convention a positive offset shows the words sooner.
        val lines = timed
            .map { it.copy(timeMs = (it.timeMs - offsetMs).coerceAtLeast(0)) }
            .sortedBy { it.timeMs }
        return Lyrics.Synced(lines)
    }
    val words = plain.joinToString("\n").trim()
    return if (words.isEmpty()) null else Lyrics.Plain(words)
}

private fun MatchResult.millis(): Long {
    val (minutes, seconds, fraction) = destructured
    // ".5" is half a second, ".05" a twentieth.
    val millis = if (fraction.isEmpty()) 0 else fraction.padEnd(3, '0').toLong()
    return minutes.toLong() * 60_000 + seconds.toLong() * 1_000 + millis
}

/** Text from an `.lrc` file, which may be UTF-8, UTF-16 or an older Windows encoding. */
fun decodeLyricsFile(bytes: ByteArray): String {
    fun startsWith(vararg mark: Int) =
        bytes.size >= mark.size && mark.indices.all { bytes[it] == mark[it].toByte() }
    fun after(mark: Int, charset: Charset) = String(bytes, mark, bytes.size - mark, charset)
    return when {
        startsWith(0xEF, 0xBB, 0xBF) -> after(3, Charsets.UTF_8)
        startsWith(0xFF, 0xFE) -> after(2, Charsets.UTF_16LE)
        startsWith(0xFE, 0xFF) -> after(2, Charsets.UTF_16BE)
        else -> try {
            // Unlike String(), this refuses bytes that are not UTF-8.
            Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
        } catch (error: CharacterCodingException) {
            String(bytes, Charset.forName("windows-1252"))
        }
    }
}
