package com.ganakya.fieldvisits.sync

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.ganakya.fieldvisits.account.Member
import com.ganakya.fieldvisits.cloud.Cloud
import com.ganakya.fieldvisits.cloud.online
import com.ganakya.fieldvisits.data.PhotoSizing
import com.ganakya.fieldvisits.data.Visit
import com.ganakya.fieldvisits.team.Shop
import com.ganakya.fieldvisits.team.sha256
import com.google.firebase.Timestamp
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.Date

/**
 * Sends a visit to the company's database.
 *
 * It is one transaction: the visit, its photo, and the shop if it's new arrive together or not at
 * all. The transaction first looks whether the visit is already there, which is what makes a retry
 * safe when an upload got through but its reply was lost. Transactions also fail straight away with
 * no signal, where a plain write would be queued out of the sync engine's sight.
 */
class FirestoreVisitApi(private val cloud: Cloud, private val member: () -> Member?) : VisitApi {

    override suspend fun upload(visit: Visit) {
        // Signed out, or someone else signed in, since this run started: leave it for its agent.
        val agent = member()?.takeIf { it.uid == visit.agentId } ?: throw IOException("Sign in to send this visit")
        val location = visit.location ?: throw ServerException(400, "This visit has no location")
        val photo = withContext(Dispatchers.IO) { UploadPhoto.read(visit.photoPath) }
            ?: throw ServerException(400, "The photo is no longer on this phone")

        val visitRef = cloud.visits(agent.companyId).document(visit.id)
        val shopId = Shop.idFor(visit.shopName)
        val shopRef = cloud.shops(agent.companyId).document(shopId)
        try {
            online(UPLOAD_TIMEOUT_MS) {
                cloud.db.runTransaction { transaction ->
                    if (transaction.get(visitRef).exists()) return@runTransaction null
                    if (!transaction.get(shopRef).exists()) {
                        transaction.set(
                            shopRef,
                            mapOf(
                                "name" to visit.shopName,
                                "lat" to location.latitude,
                                "lng" to location.longitude,
                                "createdBy" to agent.uid,
                                "createdAt" to FieldValue.serverTimestamp(),
                            ),
                        )
                    }
                    transaction.set(
                        visitRef,
                        mapOf(
                            "agentId" to agent.uid,
                            "agentName" to agent.name,
                            "shopId" to shopId,
                            "shopName" to visit.shopName,
                            "outcome" to visit.outcome.name,
                            "note" to visit.note,
                            "loggedAt" to Timestamp(Date(visit.createdAt)),
                            "receivedAt" to FieldValue.serverTimestamp(),
                            "lat" to location.latitude,
                            "lng" to location.longitude,
                            "accuracy" to location.accuracyMeters.toDouble(),
                            "locatedAt" to Timestamp(Date(location.capturedAt)),
                            "photoHash" to photo.hash,
                        ),
                    )
                    val photoRef = visitRef.collection("photo")
                    transaction.set(photoRef.document("full"), mapOf("agentId" to agent.uid, "jpeg" to Blob.fromBytes(photo.full)))
                    transaction.set(photoRef.document("thumb"), mapOf("agentId" to agent.uid, "jpeg" to Blob.fromBytes(photo.thumb)))
                    null
                }.await()
            }
        } catch (e: FirebaseFirestoreException) {
            throw e.asUploadError()
        }
    }

    private companion object {
        /** Long enough for a 300 KB photo on a weak 2G signal. */
        const val UPLOAD_TIMEOUT_MS = 90_000L
    }
}

/**
 * Sorts Firestore's errors into the sync engine's three kinds: no connection (stop, try later),
 * refused (don't retry by itself), and a passing server problem (try later).
 */
internal fun FirebaseFirestoreException.asUploadError(): Exception = when (code) {
    Code.UNAVAILABLE, Code.DEADLINE_EXCEEDED, Code.CANCELLED -> IOException("No connection", this)
    Code.PERMISSION_DENIED -> ServerException(403, "Your account isn't allowed to send this visit")
    Code.INVALID_ARGUMENT, Code.FAILED_PRECONDITION, Code.OUT_OF_RANGE -> ServerException(400)
    Code.RESOURCE_EXHAUSTED -> ServerException(429)
    // Signing in again fixes it, so it stays waiting rather than refused.
    Code.UNAUTHENTICATED -> IOException("Sign in again to send this visit", this)
    else -> ServerException(500)
}

/** The photo as it is sent: the full picture, a small one for lists, and a fingerprint. */
internal class UploadPhoto(val full: ByteArray, val thumb: ByteArray, val hash: String) {

    companion object {
        /** A Firestore document holds 1 MB at most. */
        private const val MAX_BYTES = 900_000
        private const val THUMB_SIDE = 240

        fun read(path: String?): UploadPhoto? {
            val original = path?.let(::File)?.takeIf { it.length() > 0 }?.readBytes() ?: return null
            val thumb = original.resized(THUMB_SIDE, 70) ?: return null
            // Photos are shrunk when taken; this is for one taken by an older version, or when that failed.
            val full = if (original.size <= MAX_BYTES) {
                original
            } else {
                listOf(PhotoSizing.JPEG_QUALITY, 60, 40).firstNotNullOfOrNull { quality ->
                    original.resized(PhotoSizing.MAX_SIDE, quality)?.takeIf { it.size <= MAX_BYTES }
                } ?: return null
            }
            return UploadPhoto(full, thumb, original.sha256())
        }

        private fun ByteArray.resized(maxSide: Int, quality: Int): ByteArray? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(this, 0, size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val options = BitmapFactory.Options().apply {
                inSampleSize = PhotoSizing.sampleSize(bounds.outWidth, bounds.outHeight, maxSide)
            }
            val decoded = BitmapFactory.decodeByteArray(this, 0, size, options) ?: return null
            val (width, height) = PhotoSizing.targetSize(decoded.width, decoded.height, maxSide)
            val scaled = Bitmap.createScaledBitmap(decoded, width, height, true)
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            if (scaled !== decoded) scaled.recycle()
            decoded.recycle()
            return out.toByteArray()
        }
    }
}
