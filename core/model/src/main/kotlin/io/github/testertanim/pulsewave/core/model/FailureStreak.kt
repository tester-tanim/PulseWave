package io.github.testertanim.pulsewave.core.model

/** Counts songs that fail in a row, so a queue of broken files does not race to its end. */
class FailureStreak(private val limit: Int = 3) {
    private var failures = 0

    /** Records a failed song and returns whether it is still worth trying the next one. */
    fun recordFailure(): Boolean {
        failures++
        return failures < limit
    }

    /** Call when a song plays, or when the listener starts again. */
    fun reset() {
        failures = 0
    }
}
