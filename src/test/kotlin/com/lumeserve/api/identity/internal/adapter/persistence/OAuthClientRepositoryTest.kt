package com.lumeserve.api.identity.internal.adapter.persistence

import com.lumeserve.api.identity.internal.core.domain.ClientIdentifier
import com.lumeserve.api.identity.internal.core.domain.ClientName
import com.lumeserve.api.identity.internal.core.domain.OAuthClient
import com.lumeserve.api.identity.internal.core.domain.OAuthClientKind
import com.lumeserve.api.identity.internal.core.domain.RedirectUri
import com.lumeserve.api.identity.testing.AgentBuilder
import com.lumeserve.api.identity.testing.ClientRows
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.platform.testing.IntegrationTest
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import java.time.Clock
import java.time.Duration
import java.util.UUID

@IntegrationTest
@SpringBootTest
@Import(TestDatabase::class, TestClock::class, IdentityFixtures::class)
class OAuthClientRepositoryTest(
    private val agents: AgentBuilder,
    private val rows: ClientRows,
    private val clock: Clock,
) {
    private val name = ClientName.of("Claude")
    private val callback = RedirectUri.of("https://claude.ai/api/mcp/auth_callback")

    @Nested
    inner class Insert {
        @Test
        fun `saves a registered client outside any account, read back by id and by client id`() {
            // given
            val uris =
                listOf(
                    RedirectUri.of("http://127.0.0.1/callback"),
                    RedirectUri.of("https://agent.example/callback"),
                )

            // when
            val client = agents.aClient(redirectUris = uris, name = ClientName.of("Claude Code"))

            // then
            val byId = rows.find(client.id).shouldNotBeNull()
            byId.clientId shouldBe client.clientId
            byId.kind shouldBe OAuthClientKind.REGISTERED
            byId.name.value shouldBe "Claude Code"
            byId.redirectUris shouldBe uris
            byId.fetchedAt.shouldBeNull()
            byId.createdAt shouldBe client.createdAt
            byId.lastUsedAt shouldBe client.lastUsedAt
            byId.version shouldBe 0
            rows.findByClientId(client.clientId).shouldNotBeNull().id shouldBe client.id
            rows.lockByClientId(client.clientId).shouldNotBeNull().id shouldBe client.id
        }

        @Test
        fun `saves a document's client with when it was fetched`() {
            // when
            val client = agents.aClient(kind = OAuthClientKind.METADATA_DOCUMENT)

            // then
            val read = rows.findByClientId(client.clientId).shouldNotBeNull()
            read.kind shouldBe OAuthClientKind.METADATA_DOCUMENT
            read.fetchedAt shouldBe client.fetchedAt
        }

        @Test
        fun `reads no client for an unknown id or client id`() {
            // given
            val unsaved = aDocumentClient(url())

            // then
            rows.find(unsaved.id).shouldBeNull()
            rows.findByClientId(unsaved.clientId).shouldBeNull()
            rows.lockByClientId(unsaved.clientId).shouldBeNull()
        }
    }

    @Nested
    inner class UpsertDocument {
        @Test
        fun `inserts a document's client not yet saved`() {
            // given
            val client = aDocumentClient(url())

            // when
            val saved = rows.upsertDocument(client)

            // then
            saved.id shouldBe client.id
            rows.findByClientId(client.clientId).shouldNotBeNull().id shouldBe client.id
        }

        @Test
        fun `updates a document's client in place, keeping its id, raising its version`() {
            // given
            val url = url()
            val first = rows.upsertDocument(aDocumentClient(url))
            val later = clock.instant() + Duration.ofDays(2)
            val newCallback = RedirectUri.of("https://claude.ai/new_callback")
            val again =
                OAuthClient.fromDocument(
                    url,
                    ClientName.of("Claude, renamed"),
                    listOf(newCallback),
                    later,
                )

            // when
            val saved = rows.upsertDocument(again)

            // then
            saved.id shouldBe first.id
            saved.name.value shouldBe "Claude, renamed"
            saved.redirectUris shouldBe listOf(newCallback)
            saved.fetchedAt shouldBe later
            saved.createdAt shouldBe first.createdAt
            saved.version shouldBe first.version + 1
            rows
                .find(first.id)
                .shouldNotBeNull()
                .name.value shouldBe "Claude, renamed"
            rows.find(again.id).shouldBeNull()
        }

        @Test
        fun `keeps a document's client fetched later than the one sent`() {
            // given
            val url = url()
            val newer = rows.upsertDocument(aDocumentClient(url))
            val older =
                OAuthClient.fromDocument(
                    url,
                    ClientName.of("Claude, as it was"),
                    listOf(RedirectUri.of("https://claude.ai/old_callback")),
                    clock.instant() - Duration.ofHours(1),
                )

            // when
            val saved = rows.upsertDocument(older)

            // then
            saved.id shouldBe newer.id
            saved.name shouldBe newer.name
            saved.redirectUris shouldBe newer.redirectUris
            saved.fetchedAt shouldBe newer.fetchedAt
            saved.version shouldBe newer.version
        }
    }

    @Nested
    inner class Update {
        @Test
        fun `saves what changed on a client at its version, raising it`() {
            // given
            val client = agents.aClient(kind = OAuthClientKind.METADATA_DOCUMENT)
            val later = client.createdAt + Duration.ofDays(3)
            val changed =
                OAuthClient(
                    client.id,
                    client.clientId,
                    client.kind,
                    ClientName.of("Claude, renamed"),
                    listOf(callback, RedirectUri.of("http://localhost/callback")),
                    fetchedAt = later,
                    createdAt = client.createdAt,
                    lastUsedAt = later + Duration.ofHours(1),
                    version = client.version,
                )

            // when
            val saved = rows.update(changed)

            // then
            saved.shouldBeTrue()
            val read = rows.find(client.id).shouldNotBeNull()
            read.name.value shouldBe "Claude, renamed"
            read.redirectUris shouldBe changed.redirectUris
            read.fetchedAt shouldBe later
            read.lastUsedAt shouldBe later + Duration.ofHours(1)
            read.createdAt shouldBe client.createdAt
            read.version shouldBe 1
        }

        @Test
        fun `refuses a client changed since it was read`() {
            // given
            val client = agents.aClient()
            rows.update(client)

            // when
            val saved = rows.update(client)

            // then
            saved.shouldBeFalse()
        }
    }

    private fun url() = ClientIdentifier.parse("https://claude.ai/${UUID.randomUUID()}.json")

    private fun aDocumentClient(url: ClientIdentifier) =
        OAuthClient.fromDocument(url, name, listOf(callback), clock.instant())
}
