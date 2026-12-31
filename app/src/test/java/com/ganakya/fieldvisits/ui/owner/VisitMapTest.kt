package com.ganakya.fieldvisits.ui.owner

import androidx.compose.ui.geometry.Offset
import com.ganakya.fieldvisits.team.Place
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VisitMapTest {

    @Test
    fun `places land on the tile OpenStreetMap has them on`() {
        // From the OSM wiki's formula: Connaught Place, Delhi, is on tile 11/1463/853.
        val delhi = Place(28.6315, 77.2167).toWorld()
        assertEquals(1463, (delhi.x * 2048).toInt())
        assertEquals(853, (delhi.y * 2048).toInt())
        val back = delhi.toPlace()
        assertEquals(28.6315, back.latitude, 1e-9)
        assertEquals(77.2167, back.longitude, 1e-9)
    }

    @Test
    fun `the first view shows every visit`() {
        val points = listOf(Place(28.60, 77.10), Place(28.70, 77.30), Place(28.65, 77.20)).map { it.toWorld() }
        val camera = Camera.showing(points, widthPx = 1_000f, heightPx = 1_500f, tilePx = 500f)
        val world = camera.worldPx(500f)
        points.forEach {
            assertTrue(((it.x - camera.centerX) * world) in -500.0..500.0)
            assertTrue(((it.y - camera.centerY) * world) in -750.0..750.0)
        }
    }

    @Test
    fun `a single visit is shown at street level, not zoomed in to nothing`() {
        val camera = Camera.showing(listOf(Place(28.6, 77.2).toWorld()), 1_000f, 1_500f, 500f)
        assertEquals(16.0, camera.zoom, 0.0)
    }

    @Test
    fun `zooming keeps what is under the fingers in place`() {
        val camera = Camera(0.7, 0.4, 10.0)
        val finger = Offset(200f, -300f)
        fun under() = camera.centerX + finger.x / camera.worldPx(500f)
        val before = under()
        camera.move(finger, Offset.Zero, 1.7f, 500f)
        assertEquals(before, under(), 1e-9)
    }
}
