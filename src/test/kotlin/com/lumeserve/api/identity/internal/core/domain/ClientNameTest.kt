package com.lumeserve.api.identity.internal.core.domain

import com.lumeserve.api.shared.InvalidValue
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class ClientNameTest {
    @Nested
    inner class Of {
        @Test
        fun `keeps a name, trimmed`() {
            // when
            val name = ClientName.of("  Claude ")

            // then
            name.value shouldBe "Claude"
        }

        @Test
        fun `takes 100 characters and refuses 101`() {
            // when
            val longest = ClientName.of("a".repeat(100))
            val tooLong = shouldThrow<InvalidValue> { ClientName.of("a".repeat(101)) }

            // then
            longest.value.length shouldBe 100
            tooLong.code shouldBe "identity.oauth_client.name_invalid"
            tooLong.params shouldBe mapOf("max" to 100)
        }

        @ParameterizedTest
        @ValueSource(
            strings = ["", "   ", "Claude\nCode", "Claude\u0000", "Claude\u007F", "Claude\u0085"],
        )
        fun `refuses an empty name, or one with control characters`(raw: String) {
            // when
            val refused = shouldThrow<InvalidValue> { ClientName.of(raw) }

            // then
            refused.code shouldBe "identity.oauth_client.name_invalid"
        }
    }

    @Nested
    inner class OrHostOf {
        @Test
        fun `keeps the name sent`() {
            // when
            val name = ClientName.orHostOf("Claude", "https://claude.ai/api/mcp/auth_callback")

            // then
            name.value shouldBe "Claude"
        }

        @Test
        fun `takes the URI's host when no name is sent`() {
            // when
            val none = ClientName.orHostOf(null, "https://claude.ai/api/mcp/auth_callback")
            val blank = ClientName.orHostOf("  ", "http://127.0.0.1:33418/callback")

            // then
            none.value shouldBe "claude.ai"
            blank.value shouldBe "127.0.0.1"
        }

        @Test
        fun `takes a metadata document's host when its document has no name`() {
            // when
            val name = ClientName.orHostOf(null, "https://claude.ai/oauth/mcp-client.json")

            // then
            name.value shouldBe "claude.ai"
        }

        @Test
        fun `cuts a host over 100 characters to 100`() {
            // given
            val host = "a".repeat(63) + "." + "b".repeat(63) + ".example"

            // when
            val name = ClientName.orHostOf(null, "https://$host/callback")

            // then
            name.value shouldBe host.take(100)
        }

        @Test
        fun `refuses a name sent that isn't valid`() {
            // when
            val refused =
                shouldThrow<InvalidValue> {
                    ClientName.orHostOf("a".repeat(101), "https://claude.ai/callback")
                }

            // then
            refused.code shouldBe "identity.oauth_client.name_invalid"
        }
    }
}
