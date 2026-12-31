package com.ganakya.fieldvisits.data

import android.content.Context
import androidx.core.content.edit

/** App-wide flags that don't belong in the visit database. */
class AppPreferences(context: Context) {

    private val prefs = context.getSharedPreferences("app", Context.MODE_PRIVATE)

    /** False until the agent has tapped Get started on the welcome screen. */
    var welcomeDone: Boolean
        get() = prefs.getBoolean(KEY_WELCOME_DONE, false)
        set(value) = prefs.edit { putBoolean(KEY_WELCOME_DONE, value) }

    private companion object {
        const val KEY_WELCOME_DONE = "welcome_done"
    }
}
