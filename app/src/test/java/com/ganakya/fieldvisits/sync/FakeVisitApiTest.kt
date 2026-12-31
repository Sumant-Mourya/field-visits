package com.ganakya.fieldvisits.sync

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import kotlin.random.Random

class FakeVisitApiTest {

    @Test
    fun `stores a visit once however many times it is sent`() = runTest {
        val api = FakeVisitApi(settings = { FakeServerSettings(failureRate = 0f) })

        repeat(3) { api.upload(visit("a")) }
        api.upload(visit("b"))

        assertEquals(2, api.receivedCount.value)
    }

    @Test
    fun `fails every upload while no signal is simulated`() = runTest {
        val api = FakeVisitApi(settings = { FakeServerSettings(offline = true) })

        val error = runCatching { api.upload(visit("a")) }.exceptionOrNull()

        assertTrue("expected IOException, got $error", error is IOException)
        assertEquals(0, api.receivedCount.value)
    }

    @Test
    fun `at a 100 percent failure rate no upload gets an ok reply`() = runTest {
        val api = FakeVisitApi(settings = { FakeServerSettings(failureRate = 1f) }, random = Random(7))

        repeat(20) { attempt ->
            val error = runCatching { api.upload(visit("v$attempt")) }.exceptionOrNull()
            assertTrue("attempt $attempt did not fail: $error", error is IOException || error is ServerException)
        }
    }
}
