package com.ganakya.fieldvisits.team

import android.content.Context
import com.ganakya.fieldvisits.cloud.Cloud
import com.ganakya.fieldvisits.cloud.online
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File

enum class PhotoSize(val id: String) { FULL("full"), THUMB("thumb") }

/**
 * Visit photos from the company's database. A photo never changes, so each one is downloaded once
 * and then read from this phone's cache, which Android may empty when it's short of space.
 */
class CloudPhotos(context: Context, private val cloud: Cloud) {

    private val dir = File(context.cacheDir, "team-photos")

    /** The photo as a file, or null when it isn't there or there's no signal to fetch it. */
    suspend fun file(companyId: String, visitId: String, size: PhotoSize): File? = withContext(Dispatchers.IO) {
        val file = File(dir, "$visitId-${size.id}.jpg")
        if (file.length() > 0) return@withContext file
        val jpeg = runCatching {
            online {
                cloud.visits(companyId).document(visitId).collection("photo").document(size.id).get().await()
                    .getBlob("jpeg")?.toBytes()
            }
        }.getOrNull() ?: return@withContext null
        dir.mkdirs()
        // Written next to it and swapped in, so a photo is never read half-written.
        val temp = File.createTempFile("photo", ".tmp", dir)
        temp.writeBytes(jpeg)
        if (temp.renameTo(file)) file else null.also { temp.delete() }
    }

    suspend fun clear() {
        withContext(Dispatchers.IO) { dir.deleteRecursively() }
    }
}
