package com.ganakya.fieldvisits.team

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShopTest {

    private val connaughtPlace = Place(28.6315, 77.2167)

    /** [meters] north of [connaughtPlace]. */
    private fun north(meters: Double) = Place(connaughtPlace.latitude + meters / 111_195, connaughtPlace.longitude)

    private fun shop(name: String, place: Place? = connaughtPlace) = Shop(Shop.idFor(name), name, place)

    @Test
    fun `the same shop typed differently is one shop`() {
        val id = Shop.idFor("Verma Stores")
        assertEquals(id, Shop.idFor("  verma   STORES. "))
        assertEquals(id, Shop.idFor("Verma-Stores"))
        assertNotEquals(id, Shop.idFor("Verma Store"))
        assertEquals("fits a document id", 32, id.length)
    }

    @Test
    fun `names in other scripts stay apart`() {
        // The same letters with different vowel signs are different words.
        assertNotEquals(Shop.idFor("राम"), Shop.idFor("रमा"))
        assertNotEquals(Shop.idFor("???"), Shop.idFor("!!!"))
    }

    @Test
    fun `distance follows the ground`() {
        // A degree along any great circle is the Earth's circumference / 360.
        val degree = 2 * Math.PI * 6_371_000 / 360
        assertEquals("north", degree, Place(28.0, 77.0).distanceTo(Place(29.0, 77.0)), 1.0)
        assertEquals("east, on the equator", degree, Place(0.0, 77.0).distanceTo(Place(0.0, 78.0)), 1.0)
        assertEquals("east, where parallels are half as long", degree / 2, Place(60.0, 77.0).distanceTo(Place(60.0, 78.0)), 10.0)
        assertEquals("pole to equator", degree * 90, Place(90.0, 0.0).distanceTo(Place(0.0, 45.0)), 1.0)
        assertEquals(0.0, connaughtPlace.distanceTo(connaughtPlace), 0.001)
    }

    @Test
    fun `a visit is far only beyond the limit plus the phone's own uncertainty`() {
        val shop = shop("Verma Stores")
        assertNull(shop.farDistance(north(290.0), accuracyMeters = 0f))
        assertNull("could still be at the shop", shop.farDistance(north(340.0), accuracyMeters = 50f))
        assertEquals(400.0, shop.farDistance(north(400.0), accuracyMeters = 50f)!!, 2.0)
        assertNull("no saved place to compare with", shop("New", place = null).farDistance(north(9_000.0), 5f))
    }

    @Test
    fun `before typing, nearby shops are offered, closest first`() {
        val shops = listOf(shop("Far", north(2_000.0)), shop("Near", north(200.0)), shop("Nearest", north(20.0)), shop("Unknown", null))
        assertEquals(listOf("Nearest", "Near"), suggestShops("", shops, at = connaughtPlace).map { it.name })
        assertEquals("location not known yet", emptyList<Shop>(), suggestShops("", shops, at = null))
    }

    @Test
    fun `while typing, names that start with the text come first`() {
        val shops = listOf(shop("New Verma Store"), shop("Verma Stores"), shop("Sharma"))
        assertEquals(listOf("Verma Stores", "New Verma Store"), suggestShops("ver", shops, at = null).map { it.name })
        assertEquals("already chosen", emptyList<Shop>(), suggestShops("verma stores", shops, at = null))
    }

    @Test
    fun `distances read naturally`() {
        assertEquals("350 m", formatDistance(348.0))
        assertEquals("1.2 km", formatDistance(1_234.0))
        assertEquals("1150 km", formatDistance(1_150_000.0))
    }
}
