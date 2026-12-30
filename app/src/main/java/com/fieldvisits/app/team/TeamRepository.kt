package com.fieldvisits.app.team

import android.util.Log
import com.fieldvisits.app.account.Member
import com.fieldvisits.app.account.Role
import com.fieldvisits.app.account.toMember
import com.fieldvisits.app.cloud.Cloud
import com.fieldvisits.app.cloud.online
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date

data class Company(val id: String, val name: String)

/** Days from [first] to [last], both included. */
data class DayRange(val first: LocalDate, val last: LocalDate) {
    fun startMillis(zone: ZoneId = ZoneId.systemDefault()): Long = first.atStartOfDay(zone).toInstant().toEpochMilli()
    fun endMillis(zone: ZoneId = ZoneId.systemDefault()): Long =
        last.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

    companion object {
        fun day(day: LocalDate) = DayRange(day, day)
        fun lastDays(count: Int, today: LocalDate = LocalDate.now()) = DayRange(today.minusDays(count - 1L), today)
    }
}

/** A list from the server, and whether it's only what this phone had saved because there's no signal. */
data class Synced<T>(val items: T, val fromPhone: Boolean)

/** The company's shared data. Everything read here stays live, and readable with no signal. */
class TeamRepository(private val cloud: Cloud) {

    /** The visits of [range], newest first: everyone's for an owner, their own for an agent. */
    fun visits(member: Member, range: DayRange): Flow<Synced<List<TeamVisit>>> {
        val all = cloud.visits(member.companyId)
        val visible: Query = if (member.role == Role.OWNER) all else all.whereEqualTo("agentId", member.uid)
        return visible
            .whereGreaterThanOrEqualTo("loggedAt", Timestamp(Date(range.startMillis())))
            .whereLessThan("loggedAt", Timestamp(Date(range.endMillis())))
            .orderBy("loggedAt", Query.Direction.DESCENDING)
            .live()
            .map { snapshot -> Synced(snapshot.documents.mapNotNull { it.toTeamVisit() }, snapshot.metadata.isFromCache) }
    }

    fun shops(companyId: String): Flow<List<Shop>> = cloud.shops(companyId).live().map { snapshot ->
        snapshot.documents.mapNotNull { it.toShop() }.sortedBy { it.name.lowercase() }
    }

    fun agents(companyId: String): Flow<List<Member>> = cloud.users()
        .whereEqualTo("companyId", companyId)
        .whereEqualTo("role", Role.AGENT.id)
        .live()
        .map { snapshot -> snapshot.documents.mapNotNull { it.toMember() }.sortedBy { it.name.lowercase() } }

    fun company(companyId: String): Flow<Company?> = callbackFlow {
        val registration = cloud.company(companyId).addSnapshotListener { snapshot, error ->
            if (error != null) {
                stopListening(error)
            } else if (snapshot != null && snapshot.exists()) {
                trySend(Company(companyId, snapshot.getString("name").orEmpty()))
            }
        }
        awaitClose { registration.remove() }
    }

    /** Takes away an agent's access, at once. Their account and their visits stay. */
    suspend fun removeAgent(agentId: String) = setActive(agentId, false)

    suspend fun letBackIn(agentId: String) = setActive(agentId, true)

    private suspend fun setActive(agentId: String, active: Boolean) = online {
        cloud.writeNow { update(cloud.user(agentId), "active", active) }
    }

    /** Adds a shop before anyone has been there, so agents can pick it. Its place comes later. */
    suspend fun addShop(owner: Member, name: String) = online {
        val ref = cloud.shops(owner.companyId).document(Shop.idFor(name))
        cloud.writeNow {
            if (!get(ref).exists()) {
                set(ref, mapOf("name" to name.trim(), "createdBy" to owner.uid, "createdAt" to FieldValue.serverTimestamp()))
            }
        }
    }

    suspend fun setShopPlace(companyId: String, shopId: String, place: Place) = online {
        cloud.writeNow {
            update(cloud.shops(companyId).document(shopId), "lat", place.latitude, "lng", place.longitude)
        }
    }

    suspend fun deleteShop(companyId: String, shopId: String) = online {
        cloud.writeNow { delete(cloud.shops(companyId).document(shopId)) }
    }

    suspend fun deleteVisit(companyId: String, visitId: String) = online {
        val visit = cloud.visits(companyId).document(visitId)
        cloud.writeNow {
            delete(visit.collection("photo").document("full"))
            delete(visit.collection("photo").document("thumb"))
            delete(visit)
        }
    }

    /** Another visit, from any day, with exactly the same photo. */
    suspend fun visitWithSamePhoto(companyId: String, visit: TeamVisit): TeamVisit? = online {
        cloud.visits(companyId).whereEqualTo("photoHash", visit.photoHash).limit(2).get().await()
            .documents.mapNotNull { it.toTeamVisit() }.firstOrNull { it.id != visit.id }
    }

    private fun Query.live(): Flow<QuerySnapshot> = callbackFlow {
        val registration = addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) stopListening(error) else if (snapshot != null) trySend(snapshot)
        }
        awaitClose { registration.remove() }
    }

    /**
     * The server ends a listener when access is lost: signing out, or being removed from the team.
     * The app is already moving to another screen then, so the list just stops, without an error.
     */
    private fun ProducerScope<*>.stopListening(error: Exception) {
        Log.w("Team", "Listener ended", error)
        close()
    }
}
