package io.github.zerchicken.lightlock.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CircuitBreakerTest {
    @Test
    fun theFourthActionInThreeSecondsIsAllowedAndTheFifthIsNot() {
        val breaker = CircuitBreaker()
        assertTrue(breaker.tryAct(0))
        assertTrue(breaker.tryAct(700))
        assertTrue(breaker.tryAct(1_400))
        assertFalse(breaker.isPaused(1_450))
        assertTrue(breaker.tryAct(2_100))
        assertTrue(breaker.isPaused(2_200))
        assertFalse(breaker.tryAct(2_200))
    }

    @Test
    fun staysPausedForFifteenSecondsThenWorksAgain() {
        val breaker = CircuitBreaker()
        for (t in listOf(0L, 100L, 200L, 300L)) breaker.tryAct(t)
        assertFalse(breaker.tryAct(8_000))
        assertFalse(breaker.tryAct(15_299))
        assertTrue(breaker.tryAct(15_300))
        assertFalse(breaker.isPaused(15_400))
    }

    @Test
    fun slowActionsNeverTrip() {
        val breaker = CircuitBreaker()
        for (i in 0 until 50) assertTrue("action $i", breaker.tryAct(i * 1_100L))
        assertFalse(breaker.isPaused(50 * 1_100L))
    }

    @Test
    fun aNewBurstAfterThePauseCountsFromZero() {
        val breaker = CircuitBreaker()
        repeat(4) { breaker.tryAct(it * 100L) }
        val later = 100_000L
        assertTrue(breaker.tryAct(later))
        assertTrue(breaker.tryAct(later + 100))
        assertTrue(breaker.tryAct(later + 200))
        assertFalse(breaker.isPaused(later + 250))
        assertTrue(breaker.tryAct(later + 300))
        assertTrue(breaker.isPaused(later + 350))
    }

    @Test
    fun aForgivenActionDoesNotCount() {
        val breaker = CircuitBreaker()
        repeat(3) { breaker.tryAct(it * 100L) }
        breaker.tryAct(300)
        breaker.forgive()
        assertFalse(breaker.isPaused(350))
        assertTrue(breaker.tryAct(400))
        assertTrue(breaker.isPaused(450))
    }

    @Test
    fun forgivingTheActionThatTrippedItLiftsThePause() {
        val breaker = CircuitBreaker()
        repeat(4) { breaker.tryAct(it * 100L) }
        assertTrue(breaker.isPaused(350))
        breaker.forgive()
        assertFalse(breaker.isPaused(350))
        assertTrue(breaker.tryAct(400))
    }

    @Test
    fun forgivingWithNothingToForgiveIsHarmless() {
        val breaker = CircuitBreaker()
        breaker.forgive()
        assertTrue(breaker.tryAct(0))
    }

    @Test(expected = IllegalArgumentException::class)
    fun refusesNonsenseLimits() {
        CircuitBreaker(maxActions = 0)
    }
}
