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
