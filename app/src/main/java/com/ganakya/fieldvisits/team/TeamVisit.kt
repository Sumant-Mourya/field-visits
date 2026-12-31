package com.ganakya.fieldvisits.team

import com.ganakya.fieldvisits.data.Outcome
import com.google.firebase.firestore.DocumentSnapshot

/** A visit as the company's database holds it: what the owner sees, and an agent's own history. */
data class TeamVisit(
    val id: String,
    val agentId: String,
    val agentName: String,
    val shopId: String,
    val shopName: String,
    val outcome: Outcome,
    val note: String,
    /** When the agent logged it, by their phone. */
    val loggedAt: Long,
    /** When it reached the server, by the server's own clock. */
    val receivedAt: Long,
    val place: Place,
    val accuracyMeters: Float,
    val photoHash: String,
)

/** Something about a visit the owner may want to look into. None of these is proof of anything. */
sealed interface VisitFlag {
    data class FarFromShop(val meters: Double) : VisitFlag

    /** Logged "after" it arrived: the phone's clock was ahead of the real time. */
    data object ClockAhead : VisitFlag

    /** The very same picture as another visit. Two photos taken by a camera are never identical. */
    data class SamePhoto(val otherShop: String) : VisitFlag
}

/** Checks every visit against its shop and the other visits in the list. Only flagged ones are in the result. */
fun List<TeamVisit>.flagged(shops: Collection<Shop>): Map<String, List<VisitFlag>> {
    val shopById = shops.associateBy { it.id }
    val byPhoto = filter { it.photoHash.isNotEmpty() }.groupBy { it.photoHash }
    return associate { visit ->
        visit.id to buildList {
            shopById[visit.shopId]?.farDistance(visit.place, visit.accuracyMeters)?.let { add(VisitFlag.FarFromShop(it)) }
            if (visit.loggedAt > visit.receivedAt + CLOCK_SLACK_MS) add(VisitFlag.ClockAhead)
            byPhoto[visit.photoHash]?.firstOrNull { it.id != visit.id }?.let { add(VisitFlag.SamePhoto(it.shopName)) }
        }
    }.filterValues { it.isNotEmpty() }
}

private const val CLOCK_SLACK_MS = 5 * 60_000L

fun DocumentSnapshot.toTeamVisit(): TeamVisit? {
    val loggedAt = getTimestamp("loggedAt")?.toDate()?.time ?: return null
    return TeamVisit(
        id = id,
        agentId = getString("agentId") ?: return null,
        agentName = getString("agentName").orEmpty(),
        shopId = getString("shopId").orEmpty(),
        shopName = getString("shopName") ?: return null,
        outcome = getString("outcome")?.let { name -> Outcome.entries.firstOrNull { it.name == name } } ?: return null,
        note = getString("note").orEmpty(),
        loggedAt = loggedAt,
        receivedAt = getTimestamp("receivedAt")?.toDate()?.time ?: loggedAt,
        place = Place(getDouble("lat") ?: return null, getDouble("lng") ?: return null),
        accuracyMeters = (getDouble("accuracy") ?: 0.0).toFloat(),
        photoHash = getString("photoHash").orEmpty(),
    )
}

fun DocumentSnapshot.toShop(): Shop? {
    val lat = getDouble("lat")
    val lng = getDouble("lng")
    return Shop(
        id = id,
        name = getString("name") ?: return null,
        place = if (lat != null && lng != null) Place(lat, lng) else null,
    )
}
