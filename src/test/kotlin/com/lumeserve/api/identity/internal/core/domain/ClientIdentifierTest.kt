package com.lumeserve.api.identity.internal.core.domain

import com.lumeserve.api.shared.InvalidValue
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldMatch
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.time.Instant

class ClientIdentifierTest {
    @Nested
    inner class Parse {
        @Test
        fun `takes a metadata document's https URL with a path`() {
            // when
            val clientId = ClientIdentifier.parse("https://claude.ai/oauth/mcp-client.json")

            // then
            clientId.value shouldBe "https://claude.ai/oauth/mcp-client.json"
            clientId.isDocument.shouldBeTrue()
        }

        @Test
        fun `takes a URL of 2,000 characters and refuses one of 2,001`() {
            // given
            val base = "https://agent.example/"

            // when
            val longest = ClientIdentifier.parse(base + "a".repeat(2_000 - base.length))
            val tooLong =
                shouldThrow<InvalidValue> {
                    ClientIdentifier.parse(base + "a".repeat(2_001 - base.length))
                }

            // then
            longest.value.length shouldBe 2_000
            tooLong.code shouldBe "identity.oauth_client.unknown"
        }

        @Test
        fun `takes a registered client's id`() {
            // when
            val clientId =
                ClientIdentifier.parse(
                    "lume-client-01937a2c-5b1e-7c3d-8e4f-0a1b2c3d4e5f",
                )

            // then
            clientId.isDocument.shouldBeFalse()
        }

        @ParameterizedTest
        @ValueSource(
            strings = [
                "",
                "http://agent.example/client.json",
                "https://agent.example",
                "https://agent.example/client.json#part",
                "https:/client.json",
                "https:client.json",
                "agent.example/client.json",
                "https://agent .example/client.json",
                "lume-client-",
                "lume-client-not-a-uuid",
                "lume-client-01937A2C-5B1E-7C3D-8E4F-0A1B2C3D4E5F",
                "client-01937a2c-5b1e-7c3d-8e4f-0a1b2c3d4e5f",
            ],
        )
        fun `refuses anything else as unknown`(raw: String) {
            // when
            val refused = shouldThrow<InvalidValue> { ClientIdentifier.parse(raw) }

            // then
            refused.code shouldBe "identity.oauth_client.unknown"
        }

        @Test
        fun `refuses none as unknown`() {
            // when
            val refused = shouldThrow<InvalidValue> { ClientIdentifier.parse(null) }

            // then
            refused.code shouldBe "identity.oauth_client.unknown"
        }
    }

    @Nested
    inner class Registered {
        @Test
        fun `makes a lume-client- id that parses back as a registered one`() {
            // when
            val clientId = ClientIdentifier.registered(Instant.parse("2026-12-19T10:00:00Z"))

            // then
            clientId.value shouldMatch Regex("lume-client-[0-9a-f]{8}-[0-9a-f]{4}-7[0-9a-f]{3}-.+")
            ClientIdentifier.parse(clientId.value) shouldBe clientId
            clientId.isDocument.shouldBeFalse()
        }
    }
}
