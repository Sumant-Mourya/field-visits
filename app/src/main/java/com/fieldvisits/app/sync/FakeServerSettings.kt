package com.fieldvisits.app.sync

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.updateAndGet

/** Knobs for the fake server, set from the "Test the sync" panel. */
data class FakeServerSettings(
    val offline: Boolean = false,
    val failureRate: Float = 0.3f,
    val latencyMs: Long = 700,
)

/** Keeps the fake-server settings across restarts, so a test setup isn't lost with the process. */
class FakeServerSettingsStore(context: Context) {

    private val prefs = context.getSharedPreferences("fake_server", Context.MODE_PRIVATE)

    private val state = MutableStateFlow(
        FakeServerSettings(
            offline = prefs.getBoolean(KEY_OFFLINE, false),
            failureRate = prefs.getFloat(KEY_FAILURE_RATE, FakeServerSettings().failureRate),
        ),
    )

    val settings: StateFlow<FakeServerSettings> = state.asStateFlow()

    fun update(transform: (FakeServerSettings) -> FakeServerSettings) {
        val next = state.updateAndGet(transform)
        prefs.edit {
            putBoolean(KEY_OFFLINE, next.offline)
            putFloat(KEY_FAILURE_RATE, next.failureRate)
        }
    }

    private companion object {
        const val KEY_OFFLINE = "offline"
        const val KEY_FAILURE_RATE = "failure_rate"
    }
}
