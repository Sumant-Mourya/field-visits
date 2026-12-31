package com.ganakya.fieldvisits.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Runs on a device: real JPEG decoding, scaling and EXIF rotation. */
@RunWith(AndroidJUnit4::class)
class PhotoShrinkTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun aSidewaysCameraPhotoIsShrunkAndTurnedUpright() = runTest {
        // A 12 MP landscape frame that the camera marked "rotate 90°", as phones do for portrait shots.
        val file = File(context.cacheDir, "camera.jpg")
        val big = Bitmap.createBitmap(4000, 3000, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GREEN) }
        file.outputStream().use { big.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        big.recycle()
        ExifInterface(file.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }
        val sizeBefore = file.length()

        PhotoStore(context).shrink(file.path)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        assertEquals("portrait now, 1280 px on the long side", 960, bounds.outWidth)
        assertEquals(1280, bounds.outHeight)
        assertTrue("smaller file: $sizeBefore -> ${file.length()}", file.length() < sizeBefore)
        assertTrue("no temp file left behind", File(file.path + ".tmp").exists().not())
        file.delete()
    }
}
