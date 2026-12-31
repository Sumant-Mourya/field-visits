package com.ganakya.fieldvisits.update

import com.ganakya.fieldvisits.BuildConfig
import com.ganakya.fieldvisits.account.Member
import com.ganakya.fieldvisits.account.Session
import com.ganakya.fieldvisits.cloud.Cloud
import com.ganakya.fieldvisits.cloud.live
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn

/** Knows whether there is an update to offer, and whether the app can be used without it. */
class UpdateRepository(
    private val cloud: Cloud,
    private val memory: UpdateMemory,
    private val playStore: PlayStore,
    session: Flow<Session>,
    scope: CoroutineScope,
    private val installed: Int = BuildConfig.VERSION_CODE,
) {
    /** The update to ask about now, if any. It follows changes in Firestore while the app is open. */
    val offer: StateFlow<AppUpdate?> = combine(installable(), session, memory.putOff) { installable, now, putOff ->
        installable.offerFor(installed, memory.hasCrashed, personalWord = now.person?.update)
            ?.takeIf { it.isCompulsory || !putOff.isRecentFor(it) }
    }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), null)

    /** Not now. The same update is offered again a day later. */
    fun later(update: AppUpdate) = memory.putOff(update)

    /**
     * The newer versions that this phone can really install by now. A version is often published
     * here before Google Play has it, and asking for an update that can't be had would lock people
     * out, however compulsory it is. Play is asked again each time the app is opened.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun installable(): Flow<List<AppUpdate>> = published().mapLatest { published ->
        val onPlay = if (published.any { it.link == null }) playStore.offeredVersion() ?: 0 else 0
        published.filter { it.link != null || it.versionCode <= onPlay }
    }

    /**
     * The versions newer than this one. Only as the server has just confirmed them: with no signal
     * an update can't be installed, and nobody may be kept from logging visits for that.
     */
    private fun published(): Flow<List<AppUpdate>> = cloud.updates()
        .whereGreaterThan("versionCode", installed)
        .orderBy("versionCode", Query.Direction.DESCENDING)
        .limit(MOST_READ)
        .live()
        .map { snapshot -> if (snapshot.metadata.isFromCache) emptyList() else snapshot.documents.mapNotNull { it.toAppUpdate() } }

    private val Session.person: Member?
        get() = when (this) {
            is Session.SignedIn -> member
            is Session.Removed -> member
            else -> null
        }

    private fun PutOff?.isRecentFor(update: AppUpdate): Boolean =
        this != null && versionCode == update.versionCode && System.currentTimeMillis() - at in 0 until ONE_DAY_MS

    private companion object {
        const val MOST_READ = 10L // the most that firestore.rules allows
        const val ONE_DAY_MS = 24 * 60 * 60 * 1000L
    }
}
