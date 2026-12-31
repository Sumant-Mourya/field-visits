package com.ganakya.fieldvisits.account

import android.util.Log
import com.ganakya.fieldvisits.cloud.Cloud
import com.ganakya.fieldvisits.cloud.UserMessageException
import com.ganakya.fieldvisits.cloud.online
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.tasks.await

/** Accounts, companies and who belongs to them. */
class AccountRepository(private val cloud: Cloud, private val scope: CoroutineScope) {

    /** While an account is being deleted the app stays where it is, instead of following each step. */
    private val deleting = MutableStateFlow(false)

    /**
     * Follows the signed-in person and their place in a company, live: an agent the owner removes
     * loses access while the app is open. It also works with no signal, from what was last read.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val session: StateFlow<Session> = signedInUser()
        .flatMapLatest { user -> if (user == null) flowOf(Session.SignedOut) else membership(user) }
        .combine(deleting, ::Pair)
        .filter { (_, isDeleting) -> !isDeleting }
        .map { (session, _) -> session }
        .stateIn(scope, SharingStarted.Eagerly, Session.Loading)

    val member: Member? get() = (session.value as? Session.SignedIn)?.member

    suspend fun signIn(email: String, password: String) = online {
        cloud.auth.signInWithEmailAndPassword(email.trim(), password).await()
    }

    /** For an owner. Agents don't sign up: their owner makes their account, with [addAgent]. */
    suspend fun signUp(email: String, password: String) = online {
        cloud.auth.createUserWithEmailAndPassword(email.trim(), password).await()
    }

    suspend fun sendPasswordReset(email: String) = online {
        cloud.auth.sendPasswordResetEmail(email.trim()).await()
    }

    fun signOut() = cloud.auth.signOut()

    /** Starts a company with this person as its owner. */
    suspend fun startCompany(name: String, companyName: String) = online {
        val user = currentUser()
        val company = cloud.companies().document()
        cloud.writeNow {
            set(
                company,
                mapOf(
                    "name" to companyName.trim(),
                    "ownerId" to user.uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            )
            set(cloud.user(user.uid), newMember(user, name, Role.OWNER, company.id))
        }
    }

    /**
     * Makes an agent's account, with the email and password the owner chose, and puts them on the
     * team. The owner stays signed in. It runs to the end even if the screen that asked is closed.
     */
    suspend fun addAgent(owner: Member, name: String, email: String, password: String) {
        scope.async {
            val agent = cloud.withNewAccountAuth { auth -> online { newAccount(auth, email.trim(), password) } }
            val place = cloud.user(agent.uid)
            try {
                online { cloud.writeNow { if (!get(place).exists()) set(place, newMember(agent, name, Role.AGENT, owner.companyId)) } }
            } catch (e: FirebaseFirestoreException) {
                // The server doesn't show an owner people of another company.
                throw if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) UserMessageException(EMAIL_TAKEN) else e
            }
        }.await()
    }

    /**
     * Creates the account, or takes the existing one if the password is right. That one was made a
     * moment ago, when the signal went before the agent was on the team, or its team was deleted.
     */
    private suspend fun newAccount(auth: FirebaseAuth, email: String, password: String): FirebaseUser = try {
        auth.createUserWithEmailAndPassword(email, password).await().user!!
    } catch (_: FirebaseAuthUserCollisionException) {
        try {
            auth.signInWithEmailAndPassword(email, password).await().user!!
        } catch (_: FirebaseAuthInvalidCredentialsException) {
            throw UserMessageException(EMAIL_TAKEN)
        }
    }

    /**
     * Deletes the account. An agent's visits stay with the company, as its records. For an owner
     * this deletes the whole company: every visit, photo and shop, and everyone's place in it.
     *
     * The password is asked for again, so that a phone left unlocked can't be used for this. It
     * runs to the end even if the screen that asked for it is closed.
     */
    suspend fun deleteAccount(password: String) = scope.async {
        val user = currentUser()
        online { user.reauthenticate(EmailAuthProvider.getCredential(user.email.orEmpty(), password)).await() }
        val member = when (val now = session.value) {
            is Session.SignedIn -> now.member
            is Session.Removed -> now.member
            else -> null
        }
        deleting.value = true
        try {
            when (member?.role) {
                Role.OWNER -> deleteCompany(member)
                Role.AGENT -> online { cloud.writeNow { delete(cloud.user(user.uid)) } }
                null -> Unit
            }
            online { user.delete().await() }
        } finally {
            deleting.value = false
        }
    }.await()

    private suspend fun deleteCompany(owner: Member) {
        val company = cloud.company(owner.companyId)
        deleteAll(cloud.visits(owner.companyId)) { visit ->
            val photo = visit.reference.collection("photo")
            listOf(photo.document("full"), photo.document("thumb"), visit.reference)
        }
        deleteAll(cloud.shops(owner.companyId)) { listOf(it.reference) }
        deleteAll(
            cloud.users().whereEqualTo("companyId", owner.companyId).whereEqualTo("role", Role.AGENT.id),
        ) { listOf(it.reference) }
        // Last, together: until this point the owner can still sign in and start the delete again.
        online {
            cloud.writeNow {
                delete(company)
                delete(cloud.user(owner.uid))
            }
        }
    }

    private suspend fun deleteAll(query: Query, documentsOf: (DocumentSnapshot) -> List<DocumentReference>) {
        while (true) {
            val page = online { query.limit(DELETE_PAGE).get(Source.SERVER).await() }
            if (page.isEmpty) return
            online { cloud.writeNow { page.documents.flatMap(documentsOf).forEach(::delete) } }
        }
    }

    private fun currentUser(): FirebaseUser = cloud.auth.currentUser ?: throw UserMessageException("Sign in first")

    private fun newMember(user: FirebaseUser, name: String, role: Role, companyId: String): Map<String, Any> = mapOf(
        "name" to name.trim(),
        "email" to user.email.orEmpty(),
        "role" to role.id,
        "companyId" to companyId,
        "active" to true,
        "createdAt" to FieldValue.serverTimestamp(),
    )

    private fun signedInUser(): Flow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser) }
        cloud.auth.addAuthStateListener(listener)
        awaitClose { cloud.auth.removeAuthStateListener(listener) }
    }

    private fun membership(user: FirebaseUser): Flow<Session> = memberDocument(user)
        // The listener stops at an error, for example a moment without a valid sign-in. Listen again.
        .retryWhen { error, _ ->
            Log.w(TAG, "Lost the account listener", error)
            delay(RETRY_MS)
            true
        }
        .onStart { emit(Session.Loading) }

    private fun memberDocument(user: FirebaseUser): Flow<Session> = callbackFlow {
        val registration = cloud.user(user.uid).addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            when {
                error != null -> close(error)
                snapshot == null -> Unit
                // Not in the phone's cache isn't the same as not existing: wait for the server's word.
                !snapshot.exists() && snapshot.metadata.isFromCache -> Unit
                // Being created right now. It counts once the server has accepted it.
                snapshot.metadata.hasPendingWrites() -> Unit
                else -> trySend(snapshot.toSession(user))
            }
        }
        awaitClose { registration.remove() }
    }

    private fun DocumentSnapshot.toSession(user: FirebaseUser): Session {
        val member = toMember() ?: return Session.NoTeam(user.email.orEmpty())
        return if (member.active) Session.SignedIn(member) else Session.Removed(member)
    }

    private companion object {
        /** Each visit is three documents, and one batch takes at most 500. */
        const val DELETE_PAGE = 150L
        const val RETRY_MS = 3_000L
        const val TAG = "Accounts"
        const val EMAIL_TAKEN = "This email already has an account. Use a different one."
    }
}

fun DocumentSnapshot.toMember(): Member? {
    return Member(
        uid = id,
        name = getString("name") ?: return null,
        email = getString("email").orEmpty(),
        role = Role.of(getString("role")) ?: return null,
        companyId = getString("companyId") ?: return null,
        active = getBoolean("active") ?: false,
        update = get("update") as? String,
    )
}
