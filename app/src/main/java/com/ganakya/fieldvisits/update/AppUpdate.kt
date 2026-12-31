package com.ganakya.fieldvisits.update

import com.google.firebase.firestore.DocumentSnapshot

/**
 * A newer version of the app: one document in Firestore's `updates`, named after the version. The
 * developer adds it with each release. See firebase/README.md.
 */
data class AppUpdate(
    val versionCode: Int,
    val versionName: String,
    val isCompulsory: Boolean,
    val notes: String = "",
    /** Where to get it, if that isn't Google Play. Play isn't asked about it then. */
    val link: String? = null,
)

/**
 * What to offer someone who has version [installed]: the newest update, or null if there is none.
 *
 * It is compulsory if any version they've missed was, or if the app has crashed on this phone. The
 * word on the person's own document, when there is one, decides for them instead.
 */
fun List<AppUpdate>.offerFor(installed: Int, hasCrashedHere: Boolean, personalWord: String?): AppUpdate? {
    val missed = filter { it.versionCode > installed }
    val isCompulsory = if (personalWord.isNullOrBlank()) hasCrashedHere || missed.any { it.isCompulsory } else saysCompulsory(personalWord)
    return missed.maxByOrNull { it.versionCode }?.copy(isCompulsory = isCompulsory)
}

/**
 * The word is typed by hand in the Firebase console: "compulsory" or "optional". So capitals, a
 * space and a slip in the spelling are forgiven, and anything else means optional.
 */
internal fun saysCompulsory(word: Any?): Boolean = (word as? String)?.trim()?.startsWith("comp", ignoreCase = true) == true

/** Checks every type, because the fields can be typed by hand too. */
internal fun DocumentSnapshot.toAppUpdate(): AppUpdate? {
    return AppUpdate(
        versionCode = (get("versionCode") as? Number)?.toInt() ?: return null,
        versionName = id,
        isCompulsory = saysCompulsory(get("update")),
        notes = (get("notes") as? String).orEmpty().trim(),
        link = (get("link") as? String)?.trim()?.takeIf { it.startsWith("https://") },
    )
}
