package com.ganakya.fieldvisits.sync

import com.ganakya.fieldvisits.data.Visit

/** The backend, as the app sees it. */
interface VisitApi {
    /**
     * Sends one visit, with its photo if it has one. Must be idempotent on [Visit.id]:
     * sending the same visit twice stores it once.
     *
     * @throws java.io.IOException when the request or its reply is lost on the network.
     * @throws ServerException when the server answers with an error.
     */
    suspend fun upload(visit: Visit)
}

class ServerException(val code: Int, message: String = "Server error ($code)") : Exception(message) {
    /**
     * The server refused this request (a 4xx), so sending the same visit again gets the same
     * answer. 408 (timeout) and 429 (too many requests) are the exceptions: they pass.
     */
    val isPermanent: Boolean get() = code in 400..499 && code != 408 && code != 429
}
