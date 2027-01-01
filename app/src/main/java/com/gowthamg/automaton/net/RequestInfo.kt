package com.gowthamg.automaton.net

import java.net.URL

/** What came back for a request. The [url] is where the redirects led. */
data class RequestInfo(
    val url: URL,
    val status: Int,
    val bytes: Long?,
    /** By name in lower case. */
    val headers: Map<String, String>,
    /** Tells whether two downloads got the same picture. */
    val fingerprint: String?,
    /** What the routine asked for, before any redirects. */
    val asked: URL? = null,
    /** Why there was no answer. */
    val failure: String? = null
)

/** Those that tell how old an answer is, and whether it came from a cache. */
val LOGGED_HEADERS = listOf("date", "cache-control", "age", "x-cache", "x-vercel-cache", "cf-cache-status")
