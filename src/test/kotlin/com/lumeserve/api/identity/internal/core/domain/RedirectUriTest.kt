package com.lumeserve.api.identity.internal.core.domain

import com.lumeserve.api.shared.InvalidValue
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class RedirectUriTest {
    @Nested
    inner class Of {
        @ParameterizedTest
        @ValueSource(
            strings = [
                "https://claude.ai/api/mcp/auth_callback",
                "https://agent.example/callback?client=1",
                "http://127.0.0.1/callback",
                "http://127.0.0.1:33418/callback",
                "http://[::1]:8080/callback",
                "http://localhost:3000/callback",
            ],
        )
        fun `takes https, or http on a loopback host`(raw: String) {
            // when
            val uri = RedirectUri.of(raw)

            // then
            uri.value shouldBe raw
        }

        @ParameterizedTest
        @ValueSource(
            strings = [
                "",
                "http://agent.example/callback",
                "http://127.0.0.2/callback",
                "http://localhost.agent.example/callback",
                "https://agent.example/callback#part",
                "vscode://anthropic.claude-code/callback",
                "https:/callback",
                "/callback",
                "https://agent .example/callback",
            ],
        )
        fun `refuses any other as invalid`(raw: String) {
            // when
            val refused = shouldThrow<InvalidValue> { RedirectUri.of(raw) }

            // then
            refused.code shouldBe "identity.oauth_client.redirect_invalid"
        }

        @Test
        fun `refuses none`() {
            // when
            val refused = shouldThrow<InvalidValue> { RedirectUri.of(null) }

            // then
            refused.code shouldBe "identity.oauth_client.redirect_invalid"
        }

        @Test
        fun `takes 2,000 characters and refuses 2,001`() {
            // given
            val base = "https://agent.example/"

            // when
            val longest = RedirectUri.of(base + "a".repeat(2_000 - base.length))
            val tooLong =
                shouldThrow<InvalidValue> { RedirectUri.of(base + "a".repeat(2_001 - base.length)) }

            // then
            longest.value.length shouldBe 2_000
            tooLong.code shouldBe "identity.oauth_client.redirect_invalid"
        }
    }

    @Nested
    inner class Host {
        @Test
        fun `answers the host, and whether it's a loopback one`() {
            // given
            val https = RedirectUri.of("https://claude.ai/api/mcp/auth_callback")
            val loopback = RedirectUri.of("http://[::1]:8080/callback")

            // then
            https.host shouldBe "claude.ai"
            https.isLoopback.shouldBeFalse()
            loopback.host shouldBe "[::1]"
            loopback.isLoopback.shouldBeTrue()
        }
    }

    @Nested
    inner class Matches {
        @Test
        fun `matches an https URI only exactly`() {
            // given
            val uri = RedirectUri.of("https://agent.example/callback")

            // then
            uri.matches("https://agent.example/callback").shouldBeTrue()
            uri.matches("https://agent.example/callback/").shouldBeFalse()
            uri.matches("https://agent.example:8443/callback").shouldBeFalse()
            uri.matches("https://Agent.example/callback").shouldBeFalse()
            uri.matches("https://agent.example/callback?x=1").shouldBeFalse()
        }

        @Test
        fun `matches a loopback URI on any port`() {
            // given
            val uri = RedirectUri.of("http://127.0.0.1/callback")

            // then
            uri.matches("http://127.0.0.1:33418/callback").shouldBeTrue()
            uri.matches("http://127.0.0.1:8080/callback").shouldBeTrue()
            RedirectUri
                .of("http://localhost:3000/callback")
                .matches("http://localhost/callback")
                .shouldBeTrue()
        }

        @Test
        fun `matches a loopback URI otherwise exactly`() {
            // given
            val uri = RedirectUri.of("http://127.0.0.1/callback")

            // then
            uri.matches("http://127.0.0.1:33418/other").shouldBeFalse()
            uri.matches("http://localhost:33418/callback").shouldBeFalse()
            uri.matches("https://127.0.0.1:33418/callback").shouldBeFalse()
            uri.matches("http://127.0.0.1:33418/callback?x=1").shouldBeFalse()
            uri.matches("http://127.0.0.1:33418/callback#x").shouldBeFalse()
            uri.matches("http://127.0.0.1 :33418/callback").shouldBeFalse()
        }
    }

    @Nested
    inner class WithQuery {
        @Test
        fun `adds the parameters, encoded`() {
            // given
            val uri = RedirectUri.of("https://agent.example/callback")

            // when
            val sent = uri.withQuery(mapOf("code" to "abc", "state" to "a b&c"))

            // then
            sent shouldBe "https://agent.example/callback?code=abc&state=a+b%26c"
        }

        @Test
        fun `keeps a query the URI already has`() {
            // given
            val uri = RedirectUri.of("https://agent.example/callback?client=1")

            // when
            val sent = uri.withQuery(mapOf("error" to "access_denied"))

            // then
            sent shouldBe "https://agent.example/callback?client=1&error=access_denied"
        }
    }

    @Nested
    inner class WithError {
        @Test
        fun `adds the error, the state and iss`() {
            // given
            val uri = RedirectUri.of("https://agent.example/callback")

            // when
            val sent = uri.withError("access_denied", "a b", "https://api.lumeserve.test")

            // then
            sent shouldBe
                "https://agent.example/callback?error=access_denied&state=a+b" +
                "&iss=https%3A%2F%2Fapi.lumeserve.test"
        }

        @Test
        fun `adds no state when there is none`() {
            // given
            val uri = RedirectUri.of("https://agent.example/callback")

            // when
            val sent = uri.withError("access_denied", null, "https://api.lumeserve.test")

            // then
            sent shouldBe
                "https://agent.example/callback?error=access_denied" +
                "&iss=https%3A%2F%2Fapi.lumeserve.test"
        }
    }
}
