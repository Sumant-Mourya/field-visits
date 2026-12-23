package com.fieldvisits.app.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationRulesTest {

    private val now = 1_800_000_000_000L
    private val good = LocationRules.Fix(isMock = false, accuracyMeters = 8f, ageMs = 1_000, time = now, fromGps = true)

    @Test
    fun `a fresh, precise GPS fix passes`() {
        assertNull(LocationRules.check(good, phoneTime = now))
    }

    @Test
    fun `a fix from a fake GPS app is refused, however good it looks`() {
        assertEquals(LocationProblem.MOCKED, LocationRules.check(good.copy(isMock = true), phoneTime = now))
    }

    @Test
    fun `a phone clock that disagrees with GPS time is caught`() {
        val clockSetBackTwoHours = now - 2 * 60 * 60_000L
        assertEquals(LocationProblem.CLOCK_WRONG, LocationRules.check(good, phoneTime = clockSetBackTwoHours))
        // A little drift is normal.
        assertNull(LocationRules.check(good, phoneTime = now + 60_000))
    }

    @Test
    fun `network fixes carry the phone's own time, so the clock can't be checked against them`() {
        val networkFix = good.copy(fromGps = false, accuracyMeters = 40f)
        assertNull(LocationRules.check(networkFix, phoneTime = now - 2 * 60 * 60_000L))
    }

    @Test
    fun `a vague fix is not proof of being at the shop`() {
        assertEquals(LocationProblem.NOT_PRECISE, LocationRules.check(good.copy(accuracyMeters = 800f), phoneTime = now))
    }

    @Test
    fun `an old fix is not where the agent is now`() {
        assertEquals(LocationProblem.NO_FIX, LocationRules.check(good.copy(ageMs = 10 * 60_000L), phoneTime = now))
    }

    @Test
    fun `only fake GPS and a changed clock count as tampering`() {
        assertTrue(LocationProblem.MOCKED.isTampering)
        assertTrue(LocationProblem.CLOCK_WRONG.isTampering)
        assertFalse(LocationProblem.NO_FIX.isTampering)
        assertFalse(LocationProblem.NOT_PRECISE.isTampering)
    }
}
