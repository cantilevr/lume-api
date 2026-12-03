package com.lumeserve.api.identity.internal.core.domain

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

@JvmInline
value class Token(
    val value: String,
) {
    override fun toString() = "Token(***)"

    fun hash(): TokenHash =
        TokenHash(MessageDigest.getInstance("SHA-256").digest(Base64.getUrlDecoder().decode(value)))

    companion object {
        private const val BYTES = 32
        private val random = SecureRandom()
        private val FORM = Regex("[A-Za-z0-9_-]{43}")

        fun parse(raw: String?): Token? = raw?.takeIf { FORM.matches(it) }?.let(::Token)

        fun generate(): Token {
            val bytes = ByteArray(BYTES).also(random::nextBytes)
            return Token(Base64.getUrlEncoder().withoutPadding().encodeToString(bytes))
        }
    }
}

@JvmInline
value class TokenHash(
    val value: ByteArray,
) {
    override fun toString() = "TokenHash(***)"
}
