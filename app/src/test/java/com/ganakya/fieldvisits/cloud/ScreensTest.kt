package com.ganakya.fieldvisits.cloud

import android.Manifest
import android.app.Activity
import android.graphics.Color
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.SystemClock
import android.provider.MediaStore
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import com.ganakya.fieldvisits.data.Outcome
import com.ganakya.fieldvisits.data.VisitLocation
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.Shadows.shadowOf

/**
 * Taps through both sides of the app the way a person would, from the welcome screen on. Pictures of
 * the screens are left in app/build/screens, at the size Google Play asks for (1080 × 1920).
 */
class ScreensTest : AppScreens() {

    @Test
    fun `an owner adds an agent and sees their visits`() {
        openApp {
            waitForText("Get started")
            picture("01-welcome")
            tap("Get started")

            // The owner signs up and starts a company.
            waitForText("Welcome back")
            picture("02-sign-in")
            tap("Start a company")
            type("Email", "owner@example.com")
            type("Password", PASSWORD)
            picture("03-sign-up")
            tap("Create account")
            waitForText("Your company")
            type("Your name", "Olive Owner")
            type("Company name", "Acme Foods")
            picture("04-company")
            tap("Start company")
            waitForText("Add your first agent")
            picture("05-owner-empty")

            // The owner makes the agent's account.
            tap("Add agent")
            waitForText("Add an agent")
            type("Agent's name", "Asha Rao")
            type("Email", "asha@example.com")
            type("Password", "short")
            tap("Create account")
            waitForText("Use at least 8 characters for the password")
            type("Password", PASSWORD)
            picture("05a-add-agent")
            tap("Create account")
            waitForText("Asha Rao can sign in now")
            picture("05b-agent-added")
            tap("Done")
            waitForText("0/1") // agents out today
            signOut()

            // The agent signs in with it, and logs a day's visits.
            signIn("asha@example.com")
            waitForText("No visits yet today")
            logThreeVisits()
            waitForText("Verma Stores")
            logVisitFarFromShop()
            waitForText("4/4")
            waitUntilGone("Visit saved. Syncing now.")
            letItLoad(500)
            picture("07-agent-home")
            tapIcon("Sent visits")
            waitForText("Gupta Kirana")
            letItLoad(500)
            picture("08-agent-history")
            tapIcon("Back")
            tapIcon("Settings")
            waitForText("Field agent at Acme Foods", substring = true)
            picture("09-agent-settings")
            tapIcon("Back")
            signOut()

            // The owner is back, and has something to look at.
            signIn("owner@example.com")
            waitForText("Worth a look")
            letItLoad(500)
            picture("10-owner-today")
            tap("Visits", last = true)
            waitForText("4 in this period")
            letItLoad(500)
            picture("11-owner-visits")
            tap(SHOP)
            waitForText("Delete visit")
            letItLoad(500)
            picture("12-owner-visit-detail", windowWith = "Delete visit")
            tap("The shop is here: correct its place")
            waitUntilGone("The shop is here: correct its place")
            // The dimmed part outside the sheet, which is what a person taps to close it.
            screen.onAllNodes(hasContentDescription("Close sheet")).onFirst().performSemanticsAction(SemanticsActions.OnClick)
            waitUntilGone("Delete visit")
            tap("Map")
            waitForText("© OpenStreetMap contributors", substring = true)
            letItLoad(3_000)
            picture("13-owner-map")
            tap("Reports")
            waitForText("Whole team")
            picture("14-owner-reports")
            tap("Team")
            waitForText("Add agent")
            picture("15-owner-team")
            tapIcon("More for Asha Rao")
            tap("New password")
            waitForText("New password for Asha Rao?")
            tap("Send link")
            waitForText("Email sent")
            tap("Close")
            waitUntilGone("Email sent")
            tap("Shops")
            waitForText("Add shop")
            picture("16-owner-shops")
        }
    }

    private fun signOut() {
        tapIcon("Settings")
        waitForText("Sign out")
        tap("Sign out")
        waitForText("Sign out?")
        tap("Sign out", last = true)
        waitForText("Welcome back")
    }

    /** A morning's visits, without the form. */
    private fun logThreeVisits() = onPhone {
        suspend fun log(shop: String, outcome: Outcome, note: String, color: Int, lat: Double, lng: Double) {
            val place = VisitLocation(lat, lng, accuracyMeters = 6f, capturedAt = System.currentTimeMillis())
            app.container.repository.logVisit(shop, outcome, note, app.newPhoto(color).path, place)
        }
        log(SHOP, Outcome.FOLLOW_UP, "Owner away, back on Monday", Color.rgb(184, 134, 72), 28.6315, 77.2167)
        log("Gupta Kirana", Outcome.NO_ORDER, "", Color.rgb(90, 120, 160), 28.6350, 77.2250)
        log("Verma Stores", Outcome.ORDER_PLACED, "12 cases of biscuits", Color.rgb(120, 150, 90), 28.6280, 77.2190)
        app.container.syncEngine.syncPending()
    }

    /** The whole form: camera, GPS, picking the shop, the distance warning, and the sync job after it. */
    private fun logVisitFarFromShop() {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        val gps = shadowOf(app.getSystemService(LocationManager::class.java))
        gps.setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        tapIcon("Log visit")
        waitForText("0 of 3 steps done")
        picture("06-log-visit")

        tap("Take photo")
        // The camera app writes the photo to the place the form gave it, and reports back.
        val camera = shadowOf(app).nextStartedActivityForResult
        val target = camera.intent.getParcelableExtra(MediaStore.EXTRA_OUTPUT, Uri::class.java)!!
        assertEquals(TestFileProvider.lastFile.name, target.lastPathSegment)
        app.newPhoto(Color.rgb(150, 80, 80)).copyTo(TestFileProvider.lastFile, overwrite = true)
        scenario.onActivity { shadowOf(it).receiveResult(camera.intent, Activity.RESULT_OK, null) }

        screen.waitUntil(TIMEOUT) {
            gps.simulateLocation(
                Location(LocationManager.GPS_PROVIDER).apply {
                    latitude = 28.6480 // 1.9 km north of where the shop was first seen
                    longitude = 77.2200
                    accuracy = 6f
                    time = System.currentTimeMillis()
                    elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
                },
            )
            screen.onAllNodesWithText("1 of 3 steps done").fetchSemanticsNodes().isNotEmpty()
        }
        letItLoad(500)
        picture("06a-photo-taken")
        type("Shop name", "shar")
        waitForText("Shops your team visits")
        picture("06b-log-visit-shops")
        tap(SHOP)
        waitForText("You're 1.9 km from where $SHOP is saved", substring = true)
        tap("Order placed")
        waitForText("Ready to save")
        picture("06c-log-visit-far")
        tap("Save visit")
        waitForText("Today's visits")
        app.runSyncJob()
    }

    private companion object {
        const val SHOP = "Sharma General Store"
    }
}
