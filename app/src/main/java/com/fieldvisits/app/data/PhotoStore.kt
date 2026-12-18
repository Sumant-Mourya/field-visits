package com.fieldvisits.app.data

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

/** Shop photos live in app-private storage next to the database, so they survive offline too. */
class PhotoStore(private val context: Context) {

    private val dir: File
        get() = File(context.filesDir, "photos").apply { mkdirs() }

    /** A new file for the camera app to write into, and the content:// uri to give it. */
    fun newCaptureTarget(): Pair<File, Uri> {
        val file = newFile()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return file to uri
    }

    /** Copies a picked image into app storage: the picker's read access to [source] does not last. */
    suspend fun importFrom(source: Uri): File = withContext(Dispatchers.IO) {
        val file = newFile()
        val input = context.contentResolver.openInputStream(source)
            ?: throw IOException("Could not open the picked image")
        input.use { from -> file.outputStream().use { to -> from.copyTo(to) } }
        file
    }

    fun delete(path: String?) {
        if (path != null) File(path).delete()
    }

    private fun newFile() = File(dir, "shop_${UUID.randomUUID()}.jpg")
}
