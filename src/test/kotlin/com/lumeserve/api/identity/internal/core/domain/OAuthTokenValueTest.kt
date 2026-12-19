package com.lumeserve.api.identity.internal.core.domain

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldMatch
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.junit.jupiter.params.provider.ValueSource

class OAuthTokenValueTest {
    @Nested
    inner class Generate {
        @Test
        fun `an access token is lume_at_ and 43 base64url characters`() {
            // when
            val value = OAuthTokenValue.generate(OAuthTokenKind.ACCESS)

            // then
            value.value shouldMatch Regex("lume_at_[A-Za-z0-9_-]{43}")
            value.kind shouldBe OAuthTokenKind.ACCESS
        }

        @Test
        fun `a refresh token is lume_rt_ and 43 base64url characters`() {
            // when
            val value = OAuthTokenValue.generate(OAuthTokenKind.REFRESH)

            // then
            value.value shouldMatch Regex("lume_rt_[A-Za-z0-9_-]{43}")
            value.kind shouldBe OAuthTokenKind.REFRESH
        }

        @Test
        fun `makes a different token each time`() {
            // when
            val first = OAuthTokenValue.generate(OAuthTokenKind.ACCESS)
            val second = OAuthTokenValue.generate(OAuthTokenKind.ACCESS)

            // then
            second shouldNotBe first
        }
    }

    @Nested
    inner class Parse {
        @ParameterizedTest
        @EnumSource(OAuthTokenKind::class)
        fun `reads a token of either kind back`(kind: OAuthTokenKind) {
            // given
            val value = OAuthTokenValue.generate(kind)

            // when
            val parsed = OAuthTokenValue.parse(value.value)

            // then
            parsed shouldBe value
            parsed.shouldNotBeNull().kind shouldBe kind
        }

        @ParameterizedTest
        @ValueSource(
            strings = [
                "",
                "lume_at_",
                "lume_xt_AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",
                "lume_at_AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",
                "lume_at_AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",
                "lume_at_AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA+",
                "lume_at_AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
                "LUME_AT_AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",
                " lume_at_AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",
            ],
        )
        fun `reads none from any other text`(raw: String) {
            // then
            OAuthTokenValue.parse(raw).shouldBeNull()
        }

        @Test
        fun `reads none from nothing`() {
            // then
            OAuthTokenValue.parse(null).shouldBeNull()
        }
    }

    @Nested
    inner class Hash {
        @Test
        fun `is its token's, the SHA-256 of the 32 bytes after its prefix`() {
            // given
            val value = OAuthTokenValue.generate(OAuthTokenKind.REFRESH)

            // when
            val hash = value.hash()

            // then
            value.token.value shouldBe value.value.removePrefix("lume_rt_")
            hash.value.toList() shouldContainExactly
                value.token
                    .hash()
                    .value
                    .toList()
        }

        @Test
        fun `is the same for one secret sent with either prefix`() {
            // given
            val access = OAuthTokenValue.generate(OAuthTokenKind.ACCESS)

            // when
            val asRefresh = OAuthTokenValue.parse("lume_rt_" + access.token.value).shouldNotBeNull()

            // then
            asRefresh.kind shouldBe OAuthTokenKind.REFRESH
            asRefresh.hash().value.toList() shouldContainExactly access.hash().value.toList()
        }
    }

    @Nested
    inner class ToString {
        @Test
        fun `doesn't print the token`() {
            // given
            val value = OAuthTokenValue.generate(OAuthTokenKind.ACCESS)

            // then
            value.toString() shouldBe "OAuthTokenValue(***)"
            "$value" shouldNotContain value.token.value
        }
    }
}
