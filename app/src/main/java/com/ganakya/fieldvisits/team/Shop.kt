package com.ganakya.fieldvisits.team

import com.ganakya.fieldvisits.data.VisitLocation
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class Place(val latitude: Double, val longitude: Double)

fun VisitLocation.place() = Place(latitude, longitude)

/** A shop the company visits. It has no place yet if the owner typed it in before anyone went. */
data class Shop(val id: String, val name: String, val place: Place?) {

    companion object {
        /**
         * The same shop typed two ways ("Verma Stores", " verma  stores.") gets the same id, so two
         * agents who add it with no signal end up with one shop, not two.
         */
        fun idFor(name: String): String {
            val key = Normalizer.normalize(name, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
                .map { if (it.isLetterOrDigit() || it.isCombiningMark()) it else ' ' }.joinToString("")
                .split(' ').filter { it.isNotEmpty() }.joinToString(" ")
            return key.ifEmpty { name }.toByteArray().sha256().take(32)
        }

        /** Vowel signs in Hindi and other scripts are marks, not letters, and do tell names apart. */
        private fun Char.isCombiningMark() = category.code.startsWith("M")
    }
}

fun ByteArray.sha256(): String =
    MessageDigest.getInstance("SHA-256").digest(this).joinToString("") { "%02x".format(it) }

/** Metres between two places, along the ground. */
fun Place.distanceTo(other: Place): Double {
    val lat1 = Math.toRadians(latitude)
    val lat2 = Math.toRadians(other.latitude)
    val h = sin((lat2 - lat1) / 2).pow(2) +
        cos(lat1) * cos(lat2) * sin(Math.toRadians(other.longitude - longitude) / 2).pow(2)
    return 2 * EARTH_RADIUS_M * asin(sqrt(h.coerceIn(0.0, 1.0)))
}

/**
 * How far from the shop a visit was logged, or null when it's close enough to be there: within
 * [NEAR_SHOP_M], with room for how unsure the phone was about its own location.
 */
fun Shop.farDistance(at: Place, accuracyMeters: Float): Double? =
    place?.distanceTo(at)?.takeIf { it > NEAR_SHOP_M + accuracyMeters }

/**
 * Shops to offer while the agent fills in the name: what matches the text so far, or, before
 * anything is typed, the shops they are standing next to. Nothing once the name is a known shop's.
 */
fun suggestShops(typed: String, shops: List<Shop>, at: Place?, limit: Int = 4): List<Shop> {
    val query = typed.trim()
    fun distance(shop: Shop): Double = if (at != null && shop.place != null) shop.place.distanceTo(at) else Double.MAX_VALUE
    if (query.isEmpty()) return shops.filter { distance(it) <= NEAR_SHOP_M }.sortedBy(::distance).take(limit)
    if (shops.any { it.name.equals(query, ignoreCase = true) }) return emptyList()
    return shops.filter { it.name.contains(query, ignoreCase = true) }
        .sortedWith(compareBy({ !it.name.startsWith(query, ignoreCase = true) }, ::distance, { it.name.lowercase() }))
        .take(limit)
}

fun formatDistance(meters: Double): String = when {
    meters < 1_000 -> "${(meters / 10).roundToInt() * 10} m"
    meters < 100_000 -> String.format(Locale.US, "%.1f km", meters / 1_000)
    else -> "${(meters / 1_000).roundToInt()} km"
}

/** A big shop, plus the street in front of it. */
const val NEAR_SHOP_M = 300.0

private const val EARTH_RADIUS_M = 6_371_000.0
