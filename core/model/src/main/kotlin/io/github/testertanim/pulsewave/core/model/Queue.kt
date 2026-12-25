package io.github.testertanim.pulsewave.core.model

import kotlin.random.Random

/** What happens at the end of a song or of the queue. */
enum class RepeatMode {
    Off,
    All,
    One,
    ;

    /** The mode that a single button moves on to. */
    fun next(): RepeatMode = entries[(ordinal + 1) % entries.size]
}

/**
 * The order to play in once shuffle is switched on: the entry at [current], which keeps
 * playing, and then all the others mixed.
 */
fun <T> shuffledFrom(entries: List<T>, current: Int, random: Random = Random.Default): List<T> {
    if (current !in entries.indices) return entries.shuffled(random)
    val others = entries.filterIndexed { index, _ -> index != current }
    return listOf(entries[current]) + others.shuffled(random)
}

/**
 * Keeps the order from before shuffling up to date while the queue is changed.
 *
 * Entries that left the queue are dropped. A new entry that was asked to play next follows
 * the one it follows in the queue; any other new entry goes to the end.
 *
 * @param before the unshuffled order as it was
 * @param queue what the queue holds now, in playing order
 */
fun <K : Any> unshuffledOrder(before: List<K>, queue: List<K>, playsNext: (K) -> Boolean): List<K> {
    val present = queue.toHashSet()
    val kept = before.filter(present::contains)
    val known = kept.toHashSet()
    // Which new "play next" entry comes after which entry. The null key is the very start.
    val follower = HashMap<K?, K>()
    val atEnd = mutableListOf<K>()
    queue.forEachIndexed { index, entry ->
        if (entry in known) return@forEachIndexed
        if (playsNext(entry)) follower[queue.getOrNull(index - 1)] = entry else atEnd += entry
    }

    val order = ArrayList<K>(queue.size)
    fun add(entry: K) {
        var next: K? = entry
        while (next != null) {
            order += next
            next = follower.remove(next)
        }
    }
    follower.remove(null)?.let(::add)
    kept.forEach(::add)
    atEnd.forEach(::add)
    return order
}

/** The queue as it was saved. */
data class SavedQueue(
    /** In playing order. */
    val songs: List<Song> = emptyList(),
    /** Where each of the [songs] was before shuffling, or null if the queue is not shuffled. */
    val originalPositions: List<Int>? = null,
    val current: Int = 0,
    val positionMs: Long = 0,
    val shuffle: Boolean = false,
    val repeat: RepeatMode = RepeatMode.Off,
)

/** Keeps the queue, so that it comes back after the app has been stopped. */
interface QueueStore {
    /** What was saved last. Songs whose files are gone are left out. */
    suspend fun load(): SavedQueue

    /** Saves the whole queue. This and the calls below return at once. */
    fun saveQueue(songs: List<SongId>, originalPositions: List<Int>?, current: Int, positionMs: Long)

    /** Saves which song is playing and how far it has got. */
    fun savePosition(current: Int, positionMs: Long)

    fun saveModes(shuffle: Boolean, repeat: RepeatMode)
}
