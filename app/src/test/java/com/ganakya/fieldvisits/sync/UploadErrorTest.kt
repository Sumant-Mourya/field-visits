package com.ganakya.fieldvisits.sync

import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** Which Firestore errors stop the run, which are retried, and which need a person. */
class UploadErrorTest {

    private fun error(code: Code) = FirebaseFirestoreException("test", code).asUploadError()

    @Test
    fun `no connection stops the run and is retried`() {
        listOf(Code.UNAVAILABLE, Code.DEADLINE_EXCEEDED, Code.UNAUTHENTICATED).forEach { assertTrue("$it", error(it) is IOException) }
    }

    @Test
    fun `a refusal is not retried by itself`() {
        listOf(Code.PERMISSION_DENIED, Code.INVALID_ARGUMENT).forEach { assertTrue("$it", (error(it) as ServerException).isPermanent) }
    }

    @Test
    fun `a busy or broken server is retried`() {
        listOf(Code.RESOURCE_EXHAUSTED, Code.INTERNAL, Code.ABORTED).forEach {
            assertEquals("$it", false, (error(it) as ServerException).isPermanent)
        }
    }
}
