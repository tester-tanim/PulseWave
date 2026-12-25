package io.github.testertanim.pulsewave.core.model

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class QueueTest {

    private val songs = (1..20).toList()

    @Test
    fun shuffleKeepsTheCurrentSongFirstAndLosesNothing() {
        val order = shuffledFrom(songs, current = 7, random = Random(1))

        assertEquals(8, order.first())
        assertEquals(songs, order.sorted())
        assertNotEquals(songs.filter { it != 8 }, order.drop(1))
    }

    @Test
    fun shuffleOfOneOrNoSongChangesNothing() {
        assertEquals(listOf(1), shuffledFrom(listOf(1), current = 0))
        assertEquals(emptyList<Int>(), shuffledFrom(emptyList<Int>(), current = 0))
    }

    @Test
    fun movingInAShuffledQueueDoesNotChangeTheOldOrder() {
        val order = unshuffledOrder(listOf("a", "b", "c"), listOf("c", "a", "b")) { false }

        assertEquals(listOf("a", "b", "c"), order)
    }

    @Test
    fun aRemovedSongLeavesTheOldOrderToo() {
        val order = unshuffledOrder(listOf("a", "b", "c"), listOf("c", "a")) { false }

        assertEquals(listOf("a", "c"), order)
    }

    @Test
    fun aSongAddedToTheQueueGoesToTheEnd() {
        val order = unshuffledOrder(listOf("a", "b", "c"), listOf("c", "a", "b", "new")) { false }

        assertEquals(listOf("a", "b", "c", "new"), order)
    }

    @Test
    fun aSongThatPlaysNextFollowsTheOneItFollows() {
        // "c" is playing, and "new" and "newer" were asked to come next.
        val order = unshuffledOrder(
            before = listOf("a", "b", "c", "d"),
            queue = listOf("c", "new", "newer", "d", "a", "b"),
        ) { it.startsWith("new") }

        assertEquals(listOf("a", "b", "c", "new", "newer", "d"), order)
    }

    @Test
    fun playNextAfterTheLastSongStillStaysNextToIt() {
        val order = unshuffledOrder(listOf("a", "b", "c"), listOf("c", "b", "a", "new")) {
            it == "new"
        }

        assertEquals(listOf("a", "new", "b", "c"), order)
    }

    @Test
    fun theRepeatButtonGoesRound() {
        assertEquals(RepeatMode.All, RepeatMode.Off.next())
        assertEquals(RepeatMode.One, RepeatMode.All.next())
        assertEquals(RepeatMode.Off, RepeatMode.One.next())
    }
}
