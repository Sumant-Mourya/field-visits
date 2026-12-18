package com.fieldvisits.app.ui.log

import com.fieldvisits.app.data.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VisitFormValidatorTest {

    @Test
    fun `a shop name and an outcome are enough`() {
        val errors = VisitFormValidator.validate("Sharma General Store", Outcome.ORDER_PLACED, note = "")

        assertTrue(errors.isValid)
    }

    @Test
    fun `a blank shop name is an error`() {
        val errors = VisitFormValidator.validate("   ", Outcome.NO_ORDER, note = "")

        assertFalse(errors.isValid)
        assertEquals("Enter the shop name", errors.shopName)
    }

    @Test
    fun `an outcome must be chosen`() {
        val errors = VisitFormValidator.validate("Sharma General Store", outcome = null, note = "")

        assertEquals("Choose how the visit went", errors.outcome)
        assertNull(errors.shopName)
    }

    @Test
    fun `a note over the limit is an error`() {
        val errors = VisitFormValidator.validate("Sharma", Outcome.FOLLOW_UP, note = "x".repeat(VisitFormValidator.MAX_NOTE + 1))

        assertFalse(errors.isValid)
    }
}
