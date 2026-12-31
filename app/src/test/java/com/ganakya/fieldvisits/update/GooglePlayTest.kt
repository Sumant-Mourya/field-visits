package com.ganakya.fieldvisits.update

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ganakya.fieldvisits.cloud.onPhone
import com.google.android.play.core.appupdate.testing.FakeAppUpdateManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** The Play Store's answers, from the stand-in that comes with Google's library. */
@RunWith(AndroidJUnit4::class)
class GooglePlayTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `an update counts from when Play has it`() {
        val play = FakeAppUpdateManager(context)
        play.setUpdateNotAvailable()
        assertNull(onPhone { GooglePlay(play).offeredVersion() })
        play.setUpdateAvailable(5)
        assertEquals(5, onPhone { GooglePlay(play).offeredVersion() })
    }

    @Test
    fun `without the Play Store there is nothing to offer`() = assertNull(onPhone { GooglePlay(context).offeredVersion() })
}
