package com.ganakya.fieldvisits.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.util.Log
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Shop photos live in app-private storage next to the database, so they survive offline too.
 * They only ever come from the camera: there is deliberately no way to import an existing picture.
 */
class PhotoStore(private val context: Context) {

    private val dir: File
        get() = File(context.filesDir, "photos").apply { mkdirs() }

    /** A new file for the camera app to write into, and the content:// uri to give it. */
    fun newCaptureTarget(): Pair<File, Uri> {
        val file = newFile()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return file to uri
    }

    /**
     * Makes a fresh camera photo small enough to send on a weak signal: at most
     * [PhotoSizing.MAX_SIDE] px on the long side, saved as a JPEG and turned upright. A 3–5 MB
     * camera photo becomes 150 to 300 KB. If anything goes wrong the original is kept, because
     * a big photo is better than none.
     */
    suspend fun shrink(path: String) {
        withContext(Dispatchers.IO) {
            runCatching { shrinkFile(File(path)) }
                .onFailure { Log.w("PhotoStore", "Kept the photo at full size", it) }
        }
    }

    /** Removes photos from forms that were never saved. See [deleteUnusedPhotos]. */
    suspend fun deleteUnused(used: Set<String>, olderThan: Long): Int =
        withContext(Dispatchers.IO) { deleteUnusedPhotos(dir, used, olderThan) }

    fun delete(path: String?) {
        if (path != null) File(path).delete()
    }

    private fun newFile() = File(dir, "shop_${UUID.randomUUID()}.jpg")

    private fun shrinkFile(file: File) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return
        val rotation = rotationOf(file)
        if (max(bounds.outWidth, bounds.outHeight) <= PhotoSizing.MAX_SIDE && rotation == 0) return

        // Decode at a fraction of the full size first, so a 12 MP photo never sits in memory whole.
        val options = BitmapFactory.Options().apply {
            inSampleSize = PhotoSizing.sampleSize(bounds.outWidth, bounds.outHeight)
        }
        val decoded = BitmapFactory.decodeFile(file.path, options) ?: return
        val (width, height) = PhotoSizing.targetSize(decoded.width, decoded.height)
        val matrix = Matrix().apply {
            postScale(width / decoded.width.toFloat(), height / decoded.height.toFloat())
            postRotate(rotation.toFloat())
        }
        val upright = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)

        // Write next to the original and swap it in, so the photo is never half-written.
        val temp = File(file.parentFile, "${file.name}.tmp")
        temp.outputStream().use { upright.compress(Bitmap.CompressFormat.JPEG, PhotoSizing.JPEG_QUALITY, it) }
        if (upright !== decoded) upright.recycle()
        decoded.recycle()
        if (!temp.renameTo(file)) temp.delete()
    }

    private fun rotationOf(file: File): Int =
        when (ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
}

/** How big a stored photo is. Plain Kotlin, so it is unit-tested (PhotoStoreTest). */
object PhotoSizing {
    /** Plenty to recognise a shop front, and 150 to 300 KB as a JPEG. */
    const val MAX_SIDE = 1280
    const val JPEG_QUALITY = 78

    /** The largest power of two to decode at that still leaves the long side at least [maxSide]. */
    fun sampleSize(width: Int, height: Int, maxSide: Int = MAX_SIDE): Int {
        val longSide = max(width, height)
        var sample = 1
        while (longSide / (sample * 2) >= maxSide) sample *= 2
        return sample
    }

    /** The final size: the long side becomes [maxSide] and the shape is kept. Never enlarges. */
    fun targetSize(width: Int, height: Int, maxSide: Int = MAX_SIDE): Pair<Int, Int> {
        val longSide = max(width, height)
        if (longSide <= maxSide) return width to height
        val scale = maxSide.toDouble() / longSide
        return (width * scale).roundToInt().coerceAtLeast(1) to (height * scale).roundToInt().coerceAtLeast(1)
    }
}

/**
 * Deletes files in [dir] that no visit points to and that were last changed before [olderThan]
 * (epoch millis): photos from forms that were never saved, for example when Android killed the
 * app, and half-written temp files. Recent files are kept, because a form still being filled in
 * may own one.
 */
internal fun deleteUnusedPhotos(dir: File, used: Set<String>, olderThan: Long): Int =
    dir.listFiles().orEmpty()
        .filter { it.isFile && it.absolutePath !in used && it.lastModified() < olderThan }
        .count { it.delete() }
