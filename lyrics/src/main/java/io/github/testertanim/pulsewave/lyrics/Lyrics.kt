package io.github.testertanim.pulsewave.lyrics

/** One line of synced lyrics, and when it is sung. */
data class LyricLine(val timeMs: Long, val text: String)

/** The words of a song. */
sealed interface Lyrics {
    /** Lines with times, in the order they are sung. A line with no words is a gap. */
    data class Synced(val lines: List<LyricLine>) : Lyrics

    /** Words without times. */
    data class Plain(val text: String) : Lyrics
}

/** The line being sung at [positionMs], or -1 before the first. */
fun List<LyricLine>.lineAt(positionMs: Long): Int {
    var low = 0
    var high = lastIndex
    var found = -1
    while (low <= high) {
        val middle = (low + high) / 2
        if (this[middle].timeMs <= positionMs) {
            found = middle
            low = middle + 1
        } else {
            high = middle - 1
        }
    }
    return found
}
