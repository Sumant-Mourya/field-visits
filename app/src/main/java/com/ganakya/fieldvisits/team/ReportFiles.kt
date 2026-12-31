package com.ganakya.fieldvisits.team

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Exported reports, kept only so that the app they are shared with can read them. */
class ReportFiles(private val context: Context) {

    private val dir = File(context.cacheDir, "reports")

    suspend fun save(name: String, bytes: ByteArray): Uri = withContext(Dispatchers.IO) {
        dir.deleteRecursively() // the last one has been shared by now
        dir.mkdirs()
        val file = File(dir, name).apply { writeBytes(bytes) }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    companion object {
        const val XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    }
}
