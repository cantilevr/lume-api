package com.lumeserve.api.identity.internal.core.domain

import com.lumeserve.api.shared.InvalidValue
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant

class OAuthClientTest {
    private val now = Instant.parse("2026-12-19T10:00:00Z")
    private val name = ClientName.of("Claude Code")
    private val callback = RedirectUri.of("http://127.0.0.1/callback")

    @Nested
    inner class Register {
        @Test
        fun `makes a registered client, with a lume-client- id, used now`() {
            // when
            val client = OAuthClient.register(name, listOf(callback), now)

            // then
            client.kind shouldBe OAuthClientKind.REGISTERED
            client.clientId.isDocument.shouldBeFalse()
            client.name shouldBe name
            client.redirectUris shouldBe listOf(callback)
            client.fetchedAt.shouldBeNull()
            client.createdAt shouldBe now
            client.lastUsedAt shouldBe now
            client.version shouldBe 0
        }

        @Test
        fun `takes 10 redirect URIs and refuses none or 11`() {
            // given
            val uris = (1..11).map { RedirectUri.of("https://agent.example/callback/$it") }

            // when
            val most = OAuthClient.register(name, uris.take(10), now)
            val none = shouldThrow<InvalidValue> { OAuthClient.register(name, emptyList(), now) }
            val tooMany = shouldThrow<InvalidValue> { OAuthClient.register(name, uris, now) }

            // then
            most.redirectUris.size shouldBe 10
            none.code shouldBe "identity.oauth_client.redirects_too_many"
            tooMany.code shouldBe "identity.oauth_client.redirects_too_many"
            tooMany.params shouldBe mapOf("max" to 10)
        }
    }

    @Nested
    inner class FromDocument {
        @Test
        fun `makes a document's client, fetched now`() {
            // given
            val url = ClientIdentifier.parse("https://claude.ai/oauth/mcp-client.json")

            // when
            val client = OAuthClient.fromDocument(url, name, listOf(callback), now)

            // then
            client.kind shouldBe OAuthClientKind.METADATA_DOCUMENT
            client.clientId shouldBe url
            client.fetchedAt shouldBe now
            client.lastUsedAt shouldBe now
        }

        @Test
        fun `refuses none or 11 redirect URIs`() {
            // given
            val url = ClientIdentifier.parse("https://claude.ai/oauth/mcp-client.json")
            val uris = (1..11).map { RedirectUri.of("https://claude.ai/callback/$it") }

            // when
            val none =
                shouldThrow<InvalidValue> { OAuthClient.fromDocument(url, name, emptyList(), now) }
            val tooMany =
                shouldThrow<InvalidValue> { OAuthClient.fromDocument(url, name, uris, now) }

            // then
            none.code shouldBe "identity.oauth_client.redirects_too_many"
            tooMany.code shouldBe "identity.oauth_client.redirects_too_many"
        }
    }

    @Nested
    inner class Freshness {
        private val client =
            OAuthClient.fromDocument(
                ClientIdentifier.parse("https://claude.ai/oauth/mcp-client.json"),
                name,
                listOf(callback),
                now,
            )

        @Test
        fun `is stale from a day after it was fetched`() {
            // then
            client.isStale(now + Duration.ofDays(1).minusNanos(1000)).shouldBeFalse()
            client.isStale(now + Duration.ofDays(1)).shouldBeTrue()
        }

        @Test
        fun `serves until 30 days after it was fetched`() {
            // then
            client.isServable(now + Duration.ofDays(30).minusNanos(1000)).shouldBeTrue()
            client.isServable(now + Duration.ofDays(30)).shouldBeFalse()
        }
    }

    @Test
    fun `records when it was last used`() {
        // given
        val client = OAuthClient.register(name, listOf(callback), now)

        // when
        client.use(now + Duration.ofDays(2))

        // then
        client.lastUsedAt shouldBe now + Duration.ofDays(2)
    }

    @Nested
    inner class Refresh {
        private val url = ClientIdentifier.parse("https://claude.ai/oauth/mcp-client.json")

        @Test
        fun `takes the document's name and redirect URIs, fetched now`() {
            // given
            val client = OAuthClient.fromDocument(url, name, listOf(callback), now)
            val later = now + Duration.ofDays(2)
            val renamed = ClientName.of("Claude")
            val uris = listOf(RedirectUri.of("https://claude.ai/api/mcp/auth_callback"))

            // when
            client.refresh(renamed, uris, later)

            // then
            client.name shouldBe renamed
            client.redirectUris shouldBe uris
            client.fetchedAt shouldBe later
            client.isStale(later).shouldBeFalse()
            client.createdAt shouldBe now
        }

        @Test
        fun `fails loudly on a registered client, which has no document`() {
            // given
            val client = OAuthClient.register(name, listOf(callback), now)

            // when, then
            shouldThrow<IllegalStateException> { client.refresh(name, listOf(callback), now) }
        }

        @Test
        fun `refuses none or 11 redirect URIs, changing nothing`() {
            // given
            val client = OAuthClient.fromDocument(url, name, listOf(callback), now)
            val uris = (1..11).map { RedirectUri.of("https://claude.ai/callback/$it") }

            // when
            val none = shouldThrow<InvalidValue> { client.refresh(name, emptyList(), now) }
            val tooMany = shouldThrow<InvalidValue> { client.refresh(name, uris, now) }

            // then
            none.code shouldBe "identity.oauth_client.redirects_too_many"
            tooMany.code shouldBe "identity.oauth_client.redirects_too_many"
            client.redirectUris shouldBe listOf(callback)
        }
    }
}
