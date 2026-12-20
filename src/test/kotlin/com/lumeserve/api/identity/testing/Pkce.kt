package com.lumeserve.api.identity.testing

import com.lumeserve.api.identity.internal.core.domain.CodeChallenge
import com.lumeserve.api.identity.internal.core.domain.CodeVerifier
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import kotlin.text.Charsets.US_ASCII

object Pkce {
    private val random = SecureRandom()
    private val base64Url = Base64.getUrlEncoder().withoutPadding()

    fun aVerifier(): CodeVerifier =
        CodeVerifier.of(base64Url.encodeToString(ByteArray(32).also(random::nextBytes)))

    fun challengeOf(verifier: CodeVerifier): CodeChallenge =
        CodeChallenge.of(
            base64Url.encodeToString(
                MessageDigest.getInstance("SHA-256").digest(verifier.value.toByteArray(US_ASCII)),
            ),
        )
}
