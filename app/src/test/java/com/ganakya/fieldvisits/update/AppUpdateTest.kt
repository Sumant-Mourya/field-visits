package com.ganakya.fieldvisits.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateTest {

    private fun update(versionCode: Int, compulsory: Boolean = false) = AppUpdate(versionCode, "2.$versionCode", compulsory)

    private fun List<AppUpdate>.offer(crashed: Boolean = false, word: String? = null) = offerFor(installed = 4, crashed, word)

    @Test
    fun `only a newer version is offered, and the newest of them`() {
        assertNull(emptyList<AppUpdate>().offer())
        assertNull(listOf(update(3, compulsory = true), update(4, compulsory = true)).offer(crashed = true, word = "compulsory"))
        assertEquals(update(6), listOf(update(5), update(6), update(3)).offer())
    }

    @Test
    fun `missing a compulsory version makes the newest one compulsory`() {
        assertEquals(update(6, compulsory = true), listOf(update(6), update(5, compulsory = true)).offer())
    }

    @Test
    fun `a crash makes any newer version compulsory`() {
        assertEquals(update(5, compulsory = true), listOf(update(5)).offer(crashed = true))
    }

    @Test
    fun `the word for one person wins over everything else`() {
        assertEquals(update(5, compulsory = true), listOf(update(5)).offer(word = "compulsory"))
        assertEquals(update(5), listOf(update(5, compulsory = true)).offer(crashed = true, word = "optional"))
        assertEquals("an empty word is no word", update(5, compulsory = true), listOf(update(5)).offer(crashed = true, word = " "))
    }

    @Test
    fun `a word typed by hand is read kindly`() {
        listOf("compulsory", "Compulsory ", "COMPULSORY", "compuslory", "compulsary").forEach { assertTrue(it, saysCompulsory(it)) }
        listOf("optional", "not compulsory", "", null, true, 1L).forEach { assertFalse("$it", saysCompulsory(it)) }
    }
}
