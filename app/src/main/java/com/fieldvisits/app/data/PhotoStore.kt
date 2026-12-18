package com.fieldvisits.app.data

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID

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

    fun delete(path: String?) {
        if (path != null) File(path).delete()
    }

    private fun newFile() = File(dir, "shop_${UUID.randomUUID()}.jpg")
}
