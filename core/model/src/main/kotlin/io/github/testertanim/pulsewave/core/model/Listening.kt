package io.github.testertanim.pulsewave.core.model

import kotlin.math.ceil

/** One play of a song. Recording the same song and start time again replaces it. */
data class Listen(val songId: SongId, val playedAt: Long, val listenedMs: Long)

/** Keeps what has been listened to. */
interface PlayHistory {
    /** Returns at once; the saving happens elsewhere. */
    fun record(listen: Listen)
}

private const val LONGEST_WAIT_MS = 4 * 60 * 1000L

/**
 * Measures how long the loaded song has really been heard. It counts as a play after half
 * of it, or after four minutes if that comes first. Skipped songs therefore do not count.
 *
 * A play is recorded when it starts to count, and again with its full length when the song
 * is left.
 */
class ListenTracker(
    private val history: PlayHistory,
    /** A clock that only moves forward, for measuring. */
    private val elapsedMs: () -> Long,
    /** The time of day, for saying when. */
    private val nowMs: () -> Long,
) {
    private var songId: SongId? = null
    private var durationMs = 0L
    private var heardBeforeMs = 0L
    private var playing = false
    private var playingSince = 0L
    private var startedAt = 0L
    private var counted = false
    private var speed = 1f

    /** How much of the song has gone by, which at double speed is twice the time spent. */
    private val heardMs: Long
        get() = heardBeforeMs +
            if (playing) ((elapsedMs() - playingSince) * speed.toDouble()).toLong() else 0

    /** Another song was loaded, or this one starts again. Null means none is loaded. */
    fun load(id: SongId?) {
        finish()
        songId = id
        durationMs = 0
        heardBeforeMs = 0
        counted = false
        if (playing) {
            playingSince = elapsedMs()
            startedAt = nowMs()
        }
    }

    /** What is heard from now on is a new play of the same song. */
    fun startAgain() = load(songId)

    fun setDuration(ms: Long) {
        durationMs = ms
    }

    fun setPlaying(value: Boolean) {
        if (value == playing) return
        if (value) {
            playingSince = elapsedMs()
            if (heardBeforeMs == 0L) startedAt = nowMs()
        } else {
            heardBeforeMs = heardMs
        }
        playing = value
    }

    fun setSpeed(value: Float) {
        if (value == speed) return
        if (playing) {
            // What was heard so far went by at the old speed.
            heardBeforeMs = heardMs
            playingSince = elapsedMs()
        }
        speed = value
    }

    /** How long from now until the song counts. Null when there is nothing to wait for. */
    fun msUntilCounted(): Long? {
        if (songId == null || counted || durationMs <= 0) return null
        val left = (minOf(durationMs / 2, LONGEST_WAIT_MS) - heardMs).coerceAtLeast(0)
        return ceil(left / speed.toDouble()).toLong()
    }

    /** Records the song if it has now been heard enough. */
    fun check() {
        if (msUntilCounted() != 0L) return
        counted = true
        report()
    }

    private fun finish() {
        if (msUntilCounted() == 0L) counted = true
        if (counted) report()
    }

    private fun report() {
        val id = songId ?: return
        history.record(Listen(id, startedAt, heardMs))
    }
}
