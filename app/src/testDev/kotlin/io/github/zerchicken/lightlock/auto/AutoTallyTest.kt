package io.github.zerchicken.lightlock.auto

import org.junit.Assert.assertEquals
import org.junit.Test

class AutoTallyTest {
    private fun ok() = ActionRecord(AutoAction.Back, true)
    private fun ko(why: String?) = ActionRecord(AutoAction.Click("x"), false, why = why)

    @Test
    fun countsOutcomesAndKeepsFailureDetails() {
        val tally = AutoTally()
        tally.add("NAV-01", ok())
        tally.add("NAV-01", ko("notFound"))
        tally.add("NAV-02", ko(null))
        assertEquals(1, tally.ok)
        assertEquals(2, tally.failed)
        assertEquals(listOf(AutoFailure("NAV-01", "click", "notFound"), AutoFailure("NAV-02", "click", "?")), tally.failures)
    }

    @Test
    fun keepsOnlyTheFirstFailuresButCountsAll() {
        val tally = AutoTally(maxFailures = 2)
        repeat(5) { tally.add("A-$it", ko("notFound")) }
        assertEquals(5, tally.failed)
        assertEquals(listOf("A-0", "A-1"), tally.failures.map { it.caseId })
    }
}
