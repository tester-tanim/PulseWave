package io.github.testertanim.pulsewave.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ListenTrackerTest {

    private var clock = 0L
    private val records = mutableListOf<Listen>()
    private val tracker = ListenTracker(
        history = object : PlayHistory {
            override fun record(listen: Listen) {
                records += listen
            }
        },
        elapsedMs = { clock },
        nowMs = { 1_000_000 + clock },
    )

    private val one = SongId("local:1")
    private val two = SongId("local:2")

    private fun start(id: SongId, durationMs: Long = 200_000) {
        tracker.load(id)
        tracker.setDuration(durationMs)
        tracker.setPlaying(true)
    }

    @Test
    fun `counts after half the song`() {
        start(one)

        clock = 99_000
        tracker.check()
        assertEquals(emptyList<Listen>(), records)
        assertEquals(1_000L, tracker.msUntilCounted())

        clock = 100_000
        tracker.check()
        assertEquals(listOf(Listen(one, 1_000_000, 100_000)), records)
        assertNull(tracker.msUntilCounted())
    }

    @Test
    fun `a long song counts after four minutes`() {
        start(one, durationMs = 3_600_000)

        assertEquals(240_000L, tracker.msUntilCounted())
    }

    @Test
    fun `time spent paused is not listening`() {
        start(one)
        clock = 60_000
        tracker.setPlaying(false)
        clock = 500_000
        tracker.check()
        assertEquals(emptyList<Listen>(), records)

        tracker.setPlaying(true)
        clock = 540_000
        tracker.check()

        // The play is dated from when it began, not from when it resumed.
        assertEquals(listOf(Listen(one, 1_000_000, 100_000)), records)
    }

    @Test
    fun `a skipped song does not count`() {
        start(one)
        clock = 20_000
        start(two)

        assertEquals(emptyList<Listen>(), records)
    }

    @Test
    fun `leaving a counted song saves how long it was heard`() {
        start(one)
        clock = 100_000
        tracker.check()
        clock = 180_000
        tracker.load(two)

        assertEquals(listOf(100_000L, 180_000L), records.map { it.listenedMs })
        assertEquals(1, records.map { it.songId to it.playedAt }.distinct().size)
    }

    @Test
    fun `a song left before the check still counts`() {
        start(one)
        clock = 150_000
        tracker.load(null)

        assertEquals(listOf(Listen(one, 1_000_000, 150_000)), records)
    }

    @Test
    fun `playing the same song again is another play`() {
        start(one)
        clock = 200_000
        tracker.setPlaying(false)
        tracker.startAgain()

        clock = 900_000
        tracker.setDuration(200_000)
        tracker.setPlaying(true)
        clock = 1_000_000
        tracker.check()

        assertEquals(listOf(1_000_000L, 1_900_000L), records.map { it.playedAt })
    }

    @Test
    fun `nothing counts while the length is unknown`() {
        tracker.load(one)
        tracker.setPlaying(true)
        clock = 1_000_000

        assertNull(tracker.msUntilCounted())
    }

    @Test
    fun `at double speed half the song takes half as long`() {
        start(one)
        tracker.setSpeed(2f)

        assertEquals(50_000L, tracker.msUntilCounted())
        clock = 50_000
        tracker.check()

        assertEquals(listOf(Listen(one, 1_000_000, 100_000)), records)
    }

    @Test
    fun `a change of speed keeps what was already heard`() {
        start(one)
        clock = 60_000
        tracker.setSpeed(0.5f)

        // 40 seconds of the song are still needed, which now take 80.
        assertEquals(80_000L, tracker.msUntilCounted())
        clock = 80_000
        tracker.setPlaying(false)
        tracker.setPlaying(true)

        assertEquals(60_000L, tracker.msUntilCounted())
    }
}
