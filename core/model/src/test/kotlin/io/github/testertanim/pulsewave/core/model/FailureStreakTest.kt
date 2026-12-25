package io.github.testertanim.pulsewave.core.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FailureStreakTest {
    @Test
    fun `gives up on the third failure in a row`() {
        val streak = FailureStreak(limit = 3)

        assertTrue(streak.recordFailure())
        assertTrue(streak.recordFailure())
        assertFalse(streak.recordFailure())
    }

    @Test
    fun `a song that plays starts the count again`() {
        val streak = FailureStreak(limit = 2)
        assertTrue(streak.recordFailure())

        streak.reset()

        assertTrue(streak.recordFailure())
    }
}
