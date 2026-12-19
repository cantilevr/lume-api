package com.lumeserve.api.identity.internal.core.domain

import com.lumeserve.api.shared.InvalidValue
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.NullSource
import org.junit.jupiter.params.provider.ValueSource

class CodeVerifierTest {
    @ParameterizedTest
    @ValueSource(ints = [43, 128])
    fun `takes 43 to 128 unreserved characters`(length: Int) {
        // given
        val raw = "Az09-._~".repeat(length).take(length)

        // when
        val verifier = CodeVerifier.of(raw)

        // then
        verifier.value shouldBe raw
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(
        strings = [
            "",
            "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjX",
            "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjX+",
            "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjX/",
            "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjX=",
            "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjX ",
            "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXé",
        ],
    )
    fun `refuses anything else, as an invalid code_verifier`(raw: String?) {
        // when
        val refusal = shouldThrow<InvalidValue> { CodeVerifier.of(raw) }

        // then
        refusal.code shouldBe "identity.oauth_request.invalid"
        refusal.params shouldBe mapOf("parameter" to "code_verifier")
    }

    @Test
    fun `refuses 129 characters, as an invalid code_verifier`() {
        // when
        val refusal = shouldThrow<InvalidValue> { CodeVerifier.of("a".repeat(129)) }

        // then
        refusal.code shouldBe "identity.oauth_request.invalid"
        refusal.params shouldBe mapOf("parameter" to "code_verifier")
    }

    @Test
    fun `doesn't print itself`() {
        // when
        val printed = CodeVerifier.of("a".repeat(43)).toString()

        // then
        printed shouldBe "CodeVerifier(***)"
    }
}
