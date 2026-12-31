package com.ganakya.fieldvisits.cloud

import android.content.Intent
import com.ganakya.fieldvisits.BuildConfig
import com.ganakya.fieldvisits.account.Member
import com.ganakya.fieldvisits.account.Session
import com.ganakya.fieldvisits.update.AppUpdate
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows.shadowOf

/** Updates as the developer publishes them in Firestore, and what people then see. */
class UpdatesTest : AppScreens() {

    private val offer get() = app.container.updates.offer

    @Before
    fun playHasIt() {
        app.versionOnPlay = NEXT_VERSION
    }

    /** Adds the next version, or changes the word on it. */
    private fun publish(word: String) = TestServer.edit(
        "updates/2.1.0",
        "versionCode" to NEXT_VERSION,
        "update" to word,
        "notes" to "Faster map, and totals that add up in reports.",
    )

    private suspend fun startCompany(): Member {
        app.container.accounts.signUp("owner@example.com", PASSWORD)
        app.waitFor<Session.NoTeam>()
        app.container.accounts.startCompany("Olive Owner", "Acme Foods")
        return app.waitFor<Session.SignedIn>().member
    }

    private suspend fun signInAsNewAgent(): Member {
        app.container.accounts.addAgent(startCompany(), "Asha Rao", "asha@example.com", PASSWORD)
        app.container.accounts.signOut()
        app.waitFor<Session.SignedOut>()
        app.container.accounts.signIn("asha@example.com", PASSWORD)
        return app.waitFor<Session.SignedIn>().member
    }

    private suspend fun Flow<AppUpdate?>.firstWhere(isCompulsory: Boolean) = first { it?.isCompulsory == isCompulsory }!!

    @Test
    fun `changing the word makes it compulsory`() {
        publish("optional")
        openApp {
            waitForText("Update available")
            picture("17-update-optional", windowWith = "Later")
            tap("Later")
            waitUntilGone("Update available")

            publish("compulsory")
            waitForText("This version is now old")
            assertTrue("no way past it", isAbsent("Later"))
            picture("18-update-compulsory", windowWith = "Update now")
            tap("Update now")
            val opened = shadowOf(app).nextStartedActivity
            assertEquals(Intent.ACTION_VIEW, opened.action)
            assertEquals("market://details?id=com.ganakya.fieldvisits", opened.dataString)
            waitForText("This version is now old") // still there for someone who comes back without it

            publish("optional")
            waitUntilGone("This version is now old")
        }
    }

    @Test
    fun `it is compulsory where the app crashed`() {
        app.container.updateMemory.rememberCrash()
        publish("optional")
        openApp {
            waitForText("This version is now old")
            assertTrue(isAbsent("Later"))
        }
    }

    @Test
    fun `a visit being filled in is finished first`() {
        onPhone { signInAsNewAgent() }
        app.container.preferences.welcomeDone = true
        openApp {
            tapIcon("Log visit")
            waitForText("0 of 3 steps done")
            publish("compulsory")
            onPhone { offer.firstWhere(isCompulsory = true) }
            letItLoad(300)
            assertTrue("the form is left alone", isAbsent("This version is now old"))
            tapIcon("Close")
            waitForText("This version is now old")
        }
    }

    @Test
    fun `nothing is forced before Play has it`() {
        app.versionOnPlay = null
        app.container.updateMemory.rememberCrash()
        app.container.preferences.welcomeDone = true
        publish("compulsory")
        openApp {
            waitForText("Welcome back")
            letItLoad(1_500)
            assertTrue("the app can be used", isAbsent("This version is now old"))
        }
        onPhone { delay(5_500) } // the app is closed for a while, and Play gets the update
        app.versionOnPlay = NEXT_VERSION
        openApp { waitForText("This version is now old") }
    }

    @Test
    fun `an update with its own link doesn't need Play`() {
        app.versionOnPlay = null
        publish("compulsory")
        TestServer.edit("updates/2.1.0", "link" to "https://example.com/app.apk")
        openApp {
            waitForText("This version is now old")
            tap("Update now")
            assertEquals("https://example.com/app.apk", shadowOf(app).nextStartedActivity.dataString)
        }
    }

    @Test
    fun `one person can be treated differently`() = onPhone {
        val owner = startCompany()
        publish("optional")
        offer.firstWhere(isCompulsory = false)
        TestServer.edit("users/${owner.uid}", "update" to "compulsory")
        offer.firstWhere(isCompulsory = true)
        publish("compulsory")
        TestServer.edit("users/${owner.uid}", "update" to "optional")
        offer.firstWhere(isCompulsory = false)
        Unit
    }

    @Test
    fun `with no signal nobody is stopped`() = onPhone {
        publish("compulsory")
        offer.firstWhere(isCompulsory = true)
        app.container.cloud.db.disableNetwork().await()
        offer.first { it == null }
        app.container.cloud.db.enableNetwork().await()
        offer.firstWhere(isCompulsory = true)
        Unit
    }

    private companion object {
        const val NEXT_VERSION = BuildConfig.VERSION_CODE + 1
    }
}
