package com.ganakya.fieldvisits.update

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowActivityManager.ApplicationExitInfoBuilder

@RunWith(AndroidJUnit4::class)
class UpdateMemoryTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val memory = UpdateMemory(context, installed = 4)
    private val realHandler = Thread.getDefaultUncaughtExceptionHandler()
    private var passedOn: Throwable? = null

    @Before
    fun standInForAndroid() = Thread.setDefaultUncaughtExceptionHandler { _, error -> passedOn = error }

    @After
    fun putBack() = Thread.setDefaultUncaughtExceptionHandler(realHandler)

    @Test
    fun `a crash is remembered, and Android still hears of it`() {
        context.watchForCrashes(memory)
        assertFalse(memory.hasCrashed)
        val error = IllegalStateException("boom")
        Thread.getDefaultUncaughtExceptionHandler()!!.uncaughtException(Thread.currentThread(), error)

        assertSame(error, passedOn)
        assertTrue("after a restart", UpdateMemory(context, installed = 4).hasCrashed)
        assertFalse("after the update", UpdateMemory(context, installed = 5).hasCrashed)
    }

    @Test
    fun `a freeze or native crash counts from the next start, unless an older version had it`() {
        @Suppress("DEPRECATION")
        shadowOf(context.packageManager).getInternalMutablePackageInfo(context.packageName).lastUpdateTime = 1_000
        val phone = shadowOf(context.getSystemService(ActivityManager::class.java))
        fun ended(reason: Int, at: Long) =
            phone.addApplicationExitInfo(ApplicationExitInfoBuilder.newBuilder().setReason(reason).setTimestamp(at).build())

        ended(ApplicationExitInfo.REASON_CRASH_NATIVE, at = 999)
        ended(ApplicationExitInfo.REASON_USER_REQUESTED, at = 1_001)
        context.watchForCrashes(memory)
        assertFalse(memory.hasCrashed)

        ended(ApplicationExitInfo.REASON_ANR, at = 1_002)
        context.watchForCrashes(memory)
        assertTrue(memory.hasCrashed)
    }

    @Test
    fun `the update that was put off is remembered`() {
        memory.putOff(AppUpdate(5, "2.1.0", isCompulsory = false), now = 123)
        assertEquals(PutOff(5, 123), memory.putOff.value)
        assertEquals(PutOff(5, 123), UpdateMemory(context, installed = 4).putOff.value)
    }
}
