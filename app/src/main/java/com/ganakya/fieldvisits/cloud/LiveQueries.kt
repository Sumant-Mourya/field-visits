package com.ganakya.fieldvisits.cloud

import android.util.Log
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** The query's documents, and again whenever they change. First what the phone has saved, if anything. */
fun Query.live(): Flow<QuerySnapshot> = callbackFlow {
    val registration = addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
        if (error != null) stopListening(error) else if (snapshot != null) trySend(snapshot)
    }
    awaitClose { registration.remove() }
}

/**
 * The server ends a listener when access is lost: signing out, or being removed from the team.
 * The app is already moving to another screen then, so the list just stops, without an error.
 */
fun ProducerScope<*>.stopListening(error: Exception) {
    Log.w("Cloud", "Listener ended", error)
    close()
}
