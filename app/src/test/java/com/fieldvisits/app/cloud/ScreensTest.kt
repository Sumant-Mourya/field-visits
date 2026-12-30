package com.fieldvisits.app.cloud

import android.Manifest
import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fieldvisits.app.MainActivity
import com.fieldvisits.app.data.Outcome
import com.fieldvisits.app.data.VisitLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.Duration

/**
 * Taps through both sides of the app the way a person would, from the welcome screen on. Pictures of
 * the screens are left in app/build/screens, at the size Google Play asks for (1080 × 1920).
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(
    application = TestApp::class,
    qualifiers = "w360dp-h640dp-xxhdpi",
    shadows = [TestFileProvider::class],
    instrumentedPackages = ["androidx.core.content"],
)
class ScreensTest {

    @get:Rule
    val screen = createEmptyComposeRule()

    private val app: TestApp = ApplicationProvider.getApplicationContext()
    private lateinit var scenario: ActivityScenario<MainActivity>

    @Before
    fun emptyServer() = TestServer.requireEmptyServer()

    @Test
    fun `an owner starts a company and adds an agent, who logs visits, and the owner sees them`() {
        ActivityScenario.launch(MainActivity::class.java).use { launched ->
            scenario = launched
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

    private fun signIn(email: String) {
        waitForText("Welcome back")
        type("Email", email)
        type("Password", PASSWORD)
        tap("Sign in")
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

    /** Gives pictures time to load, with the app's main thread still running. */
    private fun letItLoad(ms: Long) {
        screen.waitForIdle()
        onPhone { delay(ms) }
    }

    private fun waitForText(text: String, substring: Boolean = false) =
        screen.waitUntil(TIMEOUT) { screen.onAllNodesWithText(text, substring).fetchSemanticsNodes().isNotEmpty() }

    private fun waitUntilGone(text: String) =
        screen.waitUntil(TIMEOUT) { screen.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty() }

    private fun tap(text: String, last: Boolean = false) {
        val nodes = screen.onAllNodesWithText(text)
        (if (last) nodes.onLast() else nodes.onFirst()).scrolledTo().performClick()
        screen.waitForIdle()
    }

    private fun tapIcon(description: String) {
        screen.waitUntil(TIMEOUT) { screen.onAllNodesWithContentDescription(description).fetchSemanticsNodes().isNotEmpty() }
        screen.onAllNodes(hasContentDescription(description)).onFirst().performClick()
        screen.waitForIdle()
    }

    private fun type(label: String, text: String) {
        screen.onNode(hasSetTextAction() and hasText(label)).scrolledTo().performTextReplacement(text)
    }

    private fun SemanticsNodeInteraction.scrolledTo() = apply { runCatching { performScrollTo() } }

    private fun picture(name: String, windowWith: String? = null) {
        screen.waitForIdle()
        // A bottom sheet is a window of its own, found by something in it.
        val window = if (windowWith == null) screen.onAllNodes(isRoot()).onFirst() else screen.onNode(isRoot() and hasAnyDescendant(hasText(windowWith)))
        // Images start to fade in when they're first drawn, by the phone's clock, which only moves
        // here when told to. So the first drawing is thrown away.
        draw(window, isSheet = windowWith != null)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        val image = draw(window, isSheet = windowWith != null)
        val file = File("build/screens/$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun draw(window: SemanticsNodeInteraction, isSheet: Boolean): Bitmap {
        screen.waitForIdle()
        if (!isSheet) return window.captureToImage().asAndroidBitmap()
        return onPhone {
            withContext(Dispatchers.Main) {
                val view = (window.fetchSemanticsNode().root as ViewRootForTest).view.rootView
                Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                    it.eraseColor(Color.GRAY) // the dimmed screen behind the sheet
                    view.draw(Canvas(it))
                }
            }
        }
    }

    private companion object {
        const val PASSWORD = "test-password-1"
        const val SHOP = "Sharma General Store"
        const val TIMEOUT = 20_000L
    }
}
