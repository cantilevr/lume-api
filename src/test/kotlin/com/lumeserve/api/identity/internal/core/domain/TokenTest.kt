package com.lumeserve.api.identity.internal.core.domain

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldMatch
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.security.MessageDigest
import java.util.Base64

class TokenTest {
    @Nested
    inner class Generate {
        @Test
        fun `makes 32 random bytes, written as base64url without padding`() {
            // when
            val token = Token.generate()

            // then
            token.value shouldMatch Regex("[A-Za-z0-9_-]{43}")
            Base64.getUrlDecoder().decode(token.value).size shouldBe 32
        }

        @Test
        fun `makes a different token each time`() {
            // when
            val first = Token.generate()
            val second = Token.generate()

            // then
            second shouldNotBe first
        }
    }

    @Nested
    inner class Hash {
        @Test
        fun `is the SHA-256 of the token's bytes`() {
            // given
            val token = Token.generate()

            // when
            val hash = token.hash()

            // then
            hash.value.toList() shouldContainExactly
                MessageDigest
                    .getInstance("SHA-256")
                    .digest(Base64.getUrlDecoder().decode(token.value))
                    .toList()
        }
    }

    @Nested
    inner class ToString {
        @Test
        fun `doesn't print the token or its hash`() {
            // given
            val token = Token.generate()

            // when
            val printed = listOf(token.toString(), token.hash().toString())

            // then
            printed shouldBe listOf("Token(***)", "TokenHash(***)")
        }
    }
}
