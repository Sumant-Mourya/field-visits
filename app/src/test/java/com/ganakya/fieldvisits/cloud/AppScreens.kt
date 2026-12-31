package com.ganakya.fieldvisits.cloud

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Looper
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.ViewRootForTest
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
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ganakya.fieldvisits.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.Duration

/** The whole app on a small phone, with the hands and eyes to use it, for tests that go through its screens. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(
    application = TestApp::class,
    qualifiers = "w360dp-h640dp-xxhdpi",
    shadows = [TestFileProvider::class],
    instrumentedPackages = ["androidx.core.content"],
)
abstract class AppScreens {

    @get:Rule
    val screen = createEmptyComposeRule()

    protected val app: TestApp = ApplicationProvider.getApplicationContext()
    protected lateinit var scenario: ActivityScenario<MainActivity>

    @Before
    fun emptyServer() = TestServer.requireEmptyServer()

    protected fun openApp(block: () -> Unit) = ActivityScenario.launch(MainActivity::class.java).use { launched ->
        scenario = launched
        block()
    }

    protected fun signIn(email: String) {
        waitForText("Welcome back")
        type("Email", email)
        type("Password", PASSWORD)
        tap("Sign in")
    }

    /** Gives pictures time to load, with the app's main thread still running. */
    protected fun letItLoad(ms: Long) {
        screen.waitForIdle()
        onPhone { delay(ms) }
    }

    protected fun waitForText(text: String, substring: Boolean = false) =
        screen.waitUntil(TIMEOUT) { screen.onAllNodesWithText(text, substring).fetchSemanticsNodes().isNotEmpty() }

    protected fun isAbsent(text: String) = screen.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty()

    protected fun waitUntilGone(text: String) =
        screen.waitUntil(TIMEOUT) { screen.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty() }

    protected fun tap(text: String, last: Boolean = false) {
        val nodes = screen.onAllNodesWithText(text)
        (if (last) nodes.onLast() else nodes.onFirst()).scrolledTo().performClick()
        screen.waitForIdle()
    }

    protected fun tapIcon(description: String) {
        screen.waitUntil(TIMEOUT) { screen.onAllNodesWithContentDescription(description).fetchSemanticsNodes().isNotEmpty() }
        screen.onAllNodes(hasContentDescription(description)).onFirst().performClick()
        screen.waitForIdle()
    }

    protected fun type(label: String, text: String) {
        screen.onNode(hasSetTextAction() and hasText(label)).scrolledTo().performTextReplacement(text)
    }

    private fun SemanticsNodeInteraction.scrolledTo() = apply { runCatching { performScrollTo() } }

    protected fun picture(name: String, windowWith: String? = null) {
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

    protected companion object {
        const val PASSWORD = "test-password-1"
        const val TIMEOUT = 20_000L
    }
}
