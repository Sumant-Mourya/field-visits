package com.ganakya.fieldvisits.update

import android.content.Context
import androidx.core.content.edit
import com.ganakya.fieldvisits.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** An optional update that was answered with Later. */
data class PutOff(val versionCode: Int, val at: Long)

/** What this phone remembers for updates. None of it is sent anywhere. */
class UpdateMemory(context: Context, private val installed: Int = BuildConfig.VERSION_CODE) {

    private val prefs = context.getSharedPreferences("updates", Context.MODE_PRIVATE)

    /** Whether the installed version has crashed on this phone. Updating clears it: that's another version. */
    val hasCrashed: Boolean get() = prefs.getInt(KEY_CRASHED_VERSION, 0) == installed

    /** Written before it returns, because the app is about to end. */
    fun rememberCrash() = prefs.edit(commit = true) { putInt(KEY_CRASHED_VERSION, installed) }

    private val _putOff = MutableStateFlow(
        PutOff(prefs.getInt(KEY_PUT_OFF_VERSION, 0), prefs.getLong(KEY_PUT_OFF_AT, 0)).takeIf { it.versionCode > 0 },
    )
    val putOff: StateFlow<PutOff?> = _putOff

    fun putOff(update: AppUpdate, now: Long = System.currentTimeMillis()) {
        prefs.edit {
            putInt(KEY_PUT_OFF_VERSION, update.versionCode)
            putLong(KEY_PUT_OFF_AT, now)
        }
        _putOff.value = PutOff(update.versionCode, now)
    }

    private companion object {
        const val KEY_CRASHED_VERSION = "crashed_version"
        const val KEY_PUT_OFF_VERSION = "put_off_version"
        const val KEY_PUT_OFF_AT = "put_off_at"
    }
}
