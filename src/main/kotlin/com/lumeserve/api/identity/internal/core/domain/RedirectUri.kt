package com.lumeserve.api.identity.internal.core.domain

import com.lumeserve.api.identity.internal.core.domain.error.IdentityErrors
import com.lumeserve.api.shared.InvalidValue
import java.net.URI
import java.net.URISyntaxException
import java.net.URLEncoder
import kotlin.text.Charsets.UTF_8

@JvmInline
value class RedirectUri private constructor(
    val value: String,
) {
    val host: String get() = URI(value).host

    val isLoopback: Boolean get() = isLoopback(URI(value))

    fun matches(sent: String): Boolean {
        if (sent == value) return true
        if (!isLoopback) return false
        val theirs = uriOf(sent) ?: return false
        return withoutPort(theirs) == withoutPort(URI(value))
    }

    fun withQuery(params: Map<String, String>): String {
        val query = params.entries.joinToString("&") { (name, v) -> "${encode(name)}=${encode(v)}" }
        val joiner = if (URI(value).rawQuery == null) "?" else "&"
        return value + joiner + query
    }

    fun withError(
        error: String,
        state: String?,
        issuer: String,
    ): String =
        withQuery(
            buildMap {
                put("error", error)
                state?.let { put("state", it) }
                put("iss", issuer)
            },
        )

    companion object {
        const val MAX = 2_000
        private val LOOPBACK_HOSTS = setOf("127.0.0.1", "[::1]", "localhost")

        fun of(raw: String?): RedirectUri {
            val value = raw.orEmpty()
            if (value.length > MAX || !isAllowed(uriOf(value))) {
                throw InvalidValue(IdentityErrors.OAUTH_REDIRECT_INVALID)
            }
            return RedirectUri(value)
        }

        private fun isAllowed(uri: URI?): Boolean {
            if (uri == null || uri.host.isNullOrEmpty() || uri.rawFragment != null) return false
            return uri.scheme == "https" || (uri.scheme == "http" && isLoopback(uri))
        }

        private fun isLoopback(uri: URI) = uri.host in LOOPBACK_HOSTS

        private fun withoutPort(uri: URI) =
            listOf(
                uri.scheme,
                uri.rawUserInfo,
                uri.host,
                uri.rawPath,
                uri.rawQuery,
                uri.rawFragment,
            )

        private fun uriOf(value: String): URI? =
            try {
                URI(value)
            } catch (_: URISyntaxException) {
                null
            }

        private fun encode(text: String) = URLEncoder.encode(text, UTF_8)
    }
}
