package com.ganakya.fieldvisits.cloud

import android.content.Context
import com.ganakya.fieldvisits.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.persistentCacheSettings
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.io.IOException

/**
 * The Firebase project behind the app: sign-in and the shared database. Which project it is comes
 * from firebase.properties at build time; without that file the app uses the Firebase emulators on
 * the developer's computer, so it can be built and tried without an account.
 *
 * What each person may read and write is enforced by firebase/firestore.rules, on the server.
 */
class Cloud(private val context: Context) {

    private val app: FirebaseApp = FirebaseApp.initializeApp(
        context,
        FirebaseOptions.Builder()
            .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
            .setApplicationId(BuildConfig.FIREBASE_APP_ID)
            .setApiKey(BuildConfig.FIREBASE_API_KEY)
            .build(),
    )

    val auth: FirebaseAuth = FirebaseAuth.getInstance(app)
    val db: FirebaseFirestore = FirebaseFirestore.getInstance(app)

    /** A sign-in of its own, next to the one of the person using the app. See [withNewAccountAuth]. */
    private val newAccountAuth: FirebaseAuth by lazy {
        FirebaseAuth.getInstance(FirebaseApp.initializeApp(context, app.options, "new-account")).also {
            if (BuildConfig.FIREBASE_EMULATORS) it.useEmulator(BuildConfig.FIREBASE_EMULATOR_HOST, 9199)
        }
    }

    init {
        if (BuildConfig.FIREBASE_EMULATORS) {
            auth.useEmulator(BuildConfig.FIREBASE_EMULATOR_HOST, 9199)
            db.useEmulator(BuildConfig.FIREBASE_EMULATOR_HOST, 8180)
        }
        // What was read before stays readable with no signal.
        db.firestoreSettings = FirebaseFirestoreSettings.Builder(db.firestoreSettings)
            .setLocalCacheSettings(persistentCacheSettings { })
            .build()
    }

    /**
     * For creating an account for someone else. Firebase signs a new account in as it creates it, so
     * doing that with [auth] would sign the owner out of their own app.
     */
    suspend fun <T> withNewAccountAuth(block: suspend (FirebaseAuth) -> T): T = try {
        block(newAccountAuth)
    } finally {
        newAccountAuth.signOut()
    }

    /**
     * Writes everything in [block] together, now, or fails. A plain Firestore write is queued when
     * there's no signal and happens at some later time, which is wrong for things like removing an
     * agent: the person has to know whether it was done. A transaction is never queued.
     */
    suspend fun writeNow(block: Transaction.() -> Unit) {
        db.runTransaction { transaction ->
            transaction.block()
            null
        }.await()
    }

    fun updates(): CollectionReference = db.collection("updates")
    fun users(): CollectionReference = db.collection("users")
    fun user(uid: String): DocumentReference = users().document(uid)
    fun companies(): CollectionReference = db.collection("companies")
    fun company(id: String): DocumentReference = companies().document(id)
    fun visits(companyId: String): CollectionReference = company(companyId).collection("visits")
    fun shops(companyId: String): CollectionReference = company(companyId).collection("shops")
}

/** The app couldn't reach the server, or the server took too long. */
class NoConnectionException : IOException("No connection")

/** For calls that need the server: gives up after a while instead of waiting for ever. */
suspend fun <T> online(timeoutMs: Long = 20_000, block: suspend () -> T): T = try {
    withTimeout(timeoutMs) { block() }
} catch (_: TimeoutCancellationException) {
    throw NoConnectionException()
}
