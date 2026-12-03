package io.github.zerchicken.lightlock.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CircuitBreakerTest {
    @Test
    fun theThirdActionInTwoSecondsIsAllowedAndTheFourthIsNot() {
        val breaker = CircuitBreaker()
        assertTrue(breaker.tryAct(0))
        assertTrue(breaker.tryAct(700))
        assertTrue(breaker.tryAct(1_400))
        assertTrue(breaker.isPaused(1_500))
        assertFalse(breaker.tryAct(1_500))
    }

    @Test
    fun staysPausedForAMinuteThenWorksAgain() {
        val breaker = CircuitBreaker()
        breaker.tryAct(0)
        breaker.tryAct(100)
        breaker.tryAct(200)
        assertFalse(breaker.tryAct(30_000))
        assertFalse(breaker.tryAct(60_199))
        assertTrue(breaker.tryAct(60_200))
        assertFalse(breaker.isPaused(60_300))
    }

    @Test
    fun slowActionsNeverTrip() {
        val breaker = CircuitBreaker()
        for (i in 0 until 50) assertTrue("action $i", breaker.tryAct(i * 2_100L))
        assertFalse(breaker.isPaused(50 * 2_100L))
    }

    @Test
    fun aNewBurstAfterThePauseCountsFromZero() {
        val breaker = CircuitBreaker()
        repeat(3) { breaker.tryAct(it * 100L) }
        val later = 100_000L
        assertTrue(breaker.tryAct(later))
        assertTrue(breaker.tryAct(later + 100))
        assertFalse(breaker.isPaused(later + 150))
        assertTrue(breaker.tryAct(later + 200))
        assertTrue(breaker.isPaused(later + 250))
    }

    @Test(expected = IllegalArgumentException::class)
    fun refusesNonsenseLimits() {
        CircuitBreaker(maxActions = 0)
    }
}
