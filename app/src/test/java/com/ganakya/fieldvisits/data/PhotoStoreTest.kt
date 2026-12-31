package com.ganakya.fieldvisits.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PhotoStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `a 12 MP photo is cut to 1280 px on the long side, keeping its shape`() {
        assertEquals(1280 to 960, PhotoSizing.targetSize(4000, 3000))
        assertEquals(960 to 1280, PhotoSizing.targetSize(3000, 4000))
    }

    @Test
    fun `a photo that is already small is not enlarged`() {
        assertEquals(1200 to 900, PhotoSizing.targetSize(1200, 900))
    }

    @Test
    fun `the photo is decoded at a fraction of its size but never below the target`() {
        assertEquals(2, PhotoSizing.sampleSize(4000, 3000)) // decoded at 2000 px, then scaled to 1280
        assertEquals(4, PhotoSizing.sampleSize(8000, 6000))
        assertEquals(1, PhotoSizing.sampleSize(2400, 1600))
        assertEquals(1, PhotoSizing.sampleSize(1280, 960))
    }

    @Test
    fun `only old photos that no visit uses are deleted`() {
        val dir = folder.newFolder("photos")
        val cutoff = 1_000_000L
        val used = dir.resolve("used.jpg").apply { writeText("x"); setLastModified(cutoff - 10_000) }
        val orphan = dir.resolve("orphan.jpg").apply { writeText("x"); setLastModified(cutoff - 10_000) }
        val halfWritten = dir.resolve("photo.jpg.tmp").apply { writeText("x"); setLastModified(cutoff - 10_000) }
        val inProgress = dir.resolve("new.jpg").apply { writeText("x"); setLastModified(cutoff + 10_000) }

        val deleted = deleteUnusedPhotos(dir, used = setOf(used.absolutePath), olderThan = cutoff)

        assertEquals(2, deleted)
        assertTrue(used.exists())
        assertFalse(orphan.exists())
        assertFalse(halfWritten.exists())
        assertTrue("a form being filled in may still own it", inProgress.exists())
    }
}
