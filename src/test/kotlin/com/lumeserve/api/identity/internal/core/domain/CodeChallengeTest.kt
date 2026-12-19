package com.lumeserve.api.identity.internal.core.domain

import com.lumeserve.api.shared.InvalidValue
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.NullSource
import org.junit.jupiter.params.provider.ValueSource

class CodeChallengeTest {
    // RFC 7636, appendix B
    private val verifier = CodeVerifier.of("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk")
    private val challenge = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"

    @Nested
    inner class Of {
        @Test
        fun `takes S256's form, 43 base64url characters`() {
            // when
            val taken = CodeChallenge.of(challenge)

            // then
            taken.value shouldBe challenge
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(
            strings = [
                "",
                "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-c",
                "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cMx",
                "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-c=",
                "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw+cM",
                "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk.",
            ],
        )
        fun `refuses anything else, as an invalid code_challenge`(raw: String?) {
            // when
            val refusal = shouldThrow<InvalidValue> { CodeChallenge.of(raw) }

            // then
            refusal.code shouldBe "identity.oauth_request.invalid"
            refusal.params shouldBe mapOf("parameter" to "code_challenge")
        }

        @Test
        fun `doesn't print itself`() {
            // when
            val printed = CodeChallenge.of(challenge).toString()

            // then
            printed shouldBe "CodeChallenge(***)"
        }
    }

    @Nested
    inner class Verifies {
        @Test
        fun `is met by the verifier whose SHA-256, base64url, is the challenge`() {
            // when
            val met = CodeChallenge.of(challenge).verifies(verifier)

            // then
            met.shouldBeTrue()
        }

        @Test
        fun `isn't met by another verifier`() {
            // given
            val other = CodeVerifier.of("eBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk")

            // then
            CodeChallenge.of(challenge).verifies(other).shouldBeFalse()
        }

        @Test
        fun `isn't met by the verifier itself, as a plain challenge would be`() {
            // given
            val plain = CodeChallenge.of(verifier.value)

            // then
            plain.verifies(verifier).shouldBeFalse()
        }
    }
}
