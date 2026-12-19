package com.lumeserve.api.identity.internal.core.domain

import com.lumeserve.api.identity.internal.core.domain.error.IdentityErrors
import com.lumeserve.api.shared.InvalidValue
import java.security.MessageDigest
import java.util.Base64
import kotlin.text.Charsets.US_ASCII

@JvmInline
value class CodeChallenge private constructor(
    val value: String,
) {
    override fun toString() = "CodeChallenge(***)"

    fun verifies(verifier: CodeVerifier): Boolean {
        val digest =
            MessageDigest
                .getInstance(
                    "SHA-256",
                ).digest(verifier.value.toByteArray(US_ASCII))
        val expected = Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
        return MessageDigest.isEqual(expected.toByteArray(US_ASCII), value.toByteArray(US_ASCII))
    }

    companion object {
        private val FORM = Regex("[A-Za-z0-9_-]{43}")

        fun of(raw: String?): CodeChallenge {
            if (raw == null || !FORM.matches(raw)) {
                throw InvalidValue(
                    IdentityErrors.OAUTH_REQUEST_INVALID,
                    mapOf("parameter" to "code_challenge"),
                )
            }
            return CodeChallenge(raw)
        }
    }
}
