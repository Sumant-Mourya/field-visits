package com.ganakya.fieldvisits.location

import com.ganakya.fieldvisits.data.VisitLocation
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class) // currentTime, to check when each choice is made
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

    // Which fix is taken when GPS and Wi-Fi/network location are asked together (virtual time).

    private val atShop = VisitLocation(latitude = 28.63150, longitude = 77.21670, accuracyMeters = 8f, capturedAt = now)
    private val gpsFix = LocationRules.Candidate(atShop, fromGps = true, problem = null)
    private val wifiFix = LocationRules.Candidate(atShop.copy(latitude = 28.63160, accuracyMeters = 35f), fromGps = false, problem = null)

    private fun after(ms: Long, candidate: LocationRules.Candidate?): suspend () -> LocationRules.Candidate? =
        { delay(ms); candidate }

    private val never: suspend () -> LocationRules.Candidate? = { awaitCancellation() }

    private suspend fun choose(gps: suspend () -> LocationRules.Candidate?, network: suspend () -> LocationRules.Candidate?) =
        LocationRules.firstGoodFix(listOf(gps, network), timeout = 30.seconds)

    @Test
    fun `indoors, a good Wi-Fi fix is used when GPS has nothing`() = runTest {
        val result = choose(gps = never, network = after(1_000, wifiFix))

        assertEquals(LocationResult.Found(wifiFix.location), result)
        assertEquals("GPS gets 5 s after the Wi-Fi fix to do better", 6_000L, currentTime)
    }

    @Test
    fun `a GPS fix that comes in that time is preferred`() = runTest {
        val result = choose(gps = after(4_000, gpsFix), network = after(1_000, wifiFix))

        assertEquals(LocationResult.Found(gpsFix.location), result)
        assertEquals(4_000L, currentTime)
    }

    @Test
    fun `a good GPS fix is taken at once`() = runTest {
        val result = choose(gps = after(2_000, gpsFix), network = never)

        assertEquals(LocationResult.Found(gpsFix.location), result)
        assertEquals(2_000L, currentTime)
    }

    @Test
    fun `if GPS gives up, the Wi-Fi fix is used without waiting longer`() = runTest {
        val result = choose(gps = after(2_000, null), network = after(1_000, wifiFix))

        assertEquals(LocationResult.Found(wifiFix.location), result)
        assertEquals(2_000L, currentTime)
    }

    @Test
    fun `faking seen by either source blocks the visit, even next to a good fix`() = runTest {
        val mockedGps = gpsFix.copy(problem = LocationProblem.MOCKED)

        val result = choose(gps = after(3_000, mockedGps), network = after(1_000, wifiFix))

        assertEquals(LocationResult.Failed(LocationProblem.MOCKED), result)
    }

    @Test
    fun `with no good fix it says why`() = runTest {
        val vagueWifi = wifiFix.copy(problem = LocationProblem.NOT_PRECISE)
        assertEquals(
            LocationResult.Failed(LocationProblem.NOT_PRECISE),
            choose(gps = after(10_000, null), network = after(1_000, vagueWifi)),
        )
        assertEquals(LocationResult.Failed(LocationProblem.NO_FIX), choose(gps = never, network = never))
    }
}
