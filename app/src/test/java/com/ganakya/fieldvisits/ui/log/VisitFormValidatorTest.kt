package com.ganakya.fieldvisits.ui.log

import com.ganakya.fieldvisits.data.Outcome
import com.ganakya.fieldvisits.data.VisitLocation
import com.ganakya.fieldvisits.location.LocationProblem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VisitFormValidatorTest {

    private val photo = "/photos/shop.jpg"
    private val here = VisitLocation(latitude = 28.6139, longitude = 77.209, accuracyMeters = 8f, capturedAt = 1_000)

    private fun validate(
        shopName: String = "Sharma General Store",
        outcome: Outcome? = Outcome.ORDER_PLACED,
        note: String = "",
        photoPath: String? = photo,
        location: VisitLocation? = here,
        problem: LocationProblem? = null,
        device: LocationProblem? = null,
    ) = VisitFormValidator.validate(shopName, outcome, note, photoPath, location, problem, device)

    @Test
    fun `a shop name, an outcome, a photo and its location are enough`() {
        assertTrue(validate().isValid)
    }

    @Test
    fun `a blank shop name is an error`() {
        val errors = validate(shopName = "   ", outcome = Outcome.NO_ORDER)

        assertFalse(errors.isValid)
        assertEquals("Enter the shop name", errors.shopName)
    }

    @Test
    fun `an outcome must be chosen`() {
        val errors = validate(outcome = null)

        assertEquals("Choose how the visit went", errors.outcome)
        assertNull(errors.shopName)
    }

    @Test
    fun `a note over the limit is an error`() {
        assertFalse(validate(note = "x".repeat(VisitFormValidator.MAX_NOTE + 1)).isValid)
    }

    @Test
    fun `the photo is required`() {
        val errors = validate(photoPath = null, location = null)

        assertFalse(errors.isValid)
        assertEquals("Take a photo of the shop front", errors.photo)
        // Location is taken with the photo, so only the photo error shows.
        assertNull(errors.location)
    }

    @Test
    fun `a photo without its location can't be saved yet`() {
        val errors = validate(location = null)

        assertFalse(errors.isValid)
        assertEquals("Still getting your location", errors.location)
    }

    @Test
    fun `a fake GPS app seen while the form is open blocks saving, even with a good photo and location`() {
        val errors = validate(device = LocationProblem.MOCKED)

        assertFalse(errors.isValid)
        assertEquals(LocationProblem.MOCKED.message, errors.device)
    }

    @Test
    fun `a mock location is refused`() {
        val errors = validate(location = null, problem = LocationProblem.MOCKED)

        assertFalse(errors.isValid)
        assertEquals(LocationProblem.MOCKED.message, errors.location)
    }
}
