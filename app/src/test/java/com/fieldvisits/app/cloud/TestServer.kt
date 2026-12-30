package com.fieldvisits.app.cloud

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.os.Looper
import com.fieldvisits.app.BuildConfig
import com.fieldvisits.app.FieldVisitsApp
import com.fieldvisits.app.account.Session
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeTrue
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL

/**
 * The Firebase emulators, for tests that go all the way to the server and its rules. Tests that need
 * them are skipped when they aren't running; `npm run test:app` in the firebase folder starts them.
 */
object TestServer {
    private val host = BuildConfig.FIREBASE_EMULATOR_HOST
    private const val PROJECT = "demo-field-visits"
    private val documents = "http://$host:8080/emulator/v1/projects/$PROJECT/databases/(default)/documents"

    fun requireEmptyServer() {
        assumeTrue("The Firebase emulators aren't running", BuildConfig.FIREBASE_EMULATORS && isUp(8080) && isUp(9099))
        // Clearing can fail while the test before this one is still letting go of its connections.
        var triesLeft = 5
        while (runCatching { request("DELETE", documents) }.isFailure && --triesLeft > 0) Thread.sleep(500)
        check(triesLeft > 0) { "The Firestore emulator couldn't be cleared" }
        request("DELETE", "http://$host:9099/emulator/v1/projects/$PROJECT/accounts")
    }

    /** What is in a collection, read past the rules, as text. */
    fun contentsOf(collection: String): String = request(
        "GET",
        "http://$host:8080/v1/projects/$PROJECT/databases/(default)/documents/$collection",
        authorization = "Bearer owner",
    )

    private fun isUp(port: Int) = runCatching { Socket().use { it.connect(InetSocketAddress(host, port), 500) } }.isSuccess

    private fun request(method: String, url: String, authorization: String? = null): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.requestMethod = method
        authorization?.let { connection.setRequestProperty("Authorization", it) }
        check(connection.responseCode == 200) {
            "$method $url: ${connection.responseCode} ${connection.errorStream?.bufferedReader()?.readText()}"
        }
        return connection.inputStream.bufferedReader().readText()
    }
}

/** Runs [block] in the background while the phone's main thread keeps turning, as it would in the app. */
fun <T> onPhone(timeoutMs: Long = 60_000, block: suspend () -> T): T {
    val work = CoroutineScope(Dispatchers.Default).async { withTimeout(timeoutMs) { block() } }
    while (!work.isCompleted) {
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(5)
    }
    return runBlocking { work.await() }
}

suspend inline fun <reified S : Session> FieldVisitsApp.waitFor(): S = container.accounts.session.first { it is S } as S

/** A drawing of a shop front, in a colour of its own so that no two are the same photo by accident. */
fun FieldVisitsApp.newPhoto(color: Int = Color.rgb((0..255).random(), (0..255).random(), (0..255).random())): File {
    val file = File(filesDir, "photos/${System.nanoTime()}.jpg").apply { parentFile!!.mkdirs() }
    val bitmap = Bitmap.createBitmap(1280, 960, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(214, 226, 232)) }
    val canvas = Canvas(bitmap)
    fun box(left: Int, top: Int, right: Int, bottom: Int, fill: Int) =
        canvas.drawRect(Rect(left, top, right, bottom), Paint().apply { this.color = fill })
    box(0, 820, 1280, 960, Color.rgb(150, 150, 148)) // the street
    box(140, 180, 1140, 820, Color.rgb(238, 228, 208)) // the wall
    box(140, 180, 1140, 300, color) // the sign
    for (stripe in 0 until 10) box(140 + stripe * 100, 300, 240 + stripe * 100, 390, if (stripe % 2 == 0) color else Color.WHITE)
    box(220, 450, 700, 720, Color.rgb(92, 122, 138)) // the window
    box(800, 440, 1040, 820, Color.rgb(104, 74, 54)) // the door
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 78, it) }
    return file
}
