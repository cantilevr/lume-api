package com.lumeserve.api.identity.internal.core.application.service

import com.lumeserve.api.identity.internal.core.application.port.ClientMetadata
import com.lumeserve.api.identity.internal.core.domain.ClientIdentifier
import com.lumeserve.api.identity.internal.core.domain.ClientName
import com.lumeserve.api.identity.internal.core.domain.OAuthClient
import com.lumeserve.api.identity.internal.core.domain.OAuthClientKind
import com.lumeserve.api.identity.internal.core.domain.RedirectUri
import com.lumeserve.api.identity.testing.AgentBuilder
import com.lumeserve.api.identity.testing.ClientRows
import com.lumeserve.api.identity.testing.FakeClientMetadataFetcher
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.platform.error.Refused
import com.lumeserve.api.platform.testing.IntegrationTest
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import java.time.Duration
import java.util.UUID

@IntegrationTest
@SpringBootTest
@Import(TestDatabase::class, TestClock::class, IdentityFixtures::class)
class ClientResolverTest(
    private val resolver: ClientResolver,
    private val fetcher: FakeClientMetadataFetcher,
    private val agents: AgentBuilder,
    private val clients: ClientRows,
    private val clock: TestClock,
) {
    @Nested
    inner class Registered {
        @Test
        fun `a registered client is read as saved, never fetched`() {
            // given
            val client = agents.aClient()

            // when
            val resolved = resolver.resolve(client.clientId)

            // then
            resolved.client.id shouldBe client.id
            resolved.client.redirectUris shouldBe client.redirectUris
            resolved.fetched.shouldBeFalse()
            fetcher.fetchesOf(client.clientId) shouldBe 0
        }

        @Test
        fun `an unknown registered id is unknown`() {
            // given
            val clientId = ClientIdentifier.parse("lume-client-${UUID.randomUUID()}")

            // when
            val refused = shouldThrow<Refused> { resolver.resolve(clientId) }

            // then
            refused.code.key shouldBe "identity.oauth_client.unknown"
        }
    }

    @Nested
    inner class Fetched {
        @Test
        fun `a new document's client takes its name and redirect URIs, fetched, and isn't saved`() {
            // given
            val url = aUrl()
            fetcher.serve(url, aDocument(url, name = "Claude", redirects = listOf(CALLBACK, OTHER)))

            // when
            val resolved = resolver.resolve(url)

            // then
            resolved.fetched.shouldBeTrue()
            resolved.client.kind shouldBe OAuthClientKind.METADATA_DOCUMENT
            resolved.client.clientId shouldBe url
            resolved.client.name.value shouldBe "Claude"
            resolved.client.redirectUris.map { it.value } shouldContainExactly
                listOf(CALLBACK, OTHER)
            resolved.client.fetchedAt shouldBe clock.instant()
            clients.findByClientId(url).shouldBeNull()
        }

        @Test
        fun `a document with no name is named after its URL's host`() {
            // given
            val url = aUrl()
            fetcher.serve(url, aDocument(url, name = null))

            // when
            val resolved = resolver.resolve(url)

            // then
            resolved.client.name.value shouldBe "agent.example"
        }

        @Test
        fun `a document that says its auth method is none is taken`() {
            // given
            val url = aUrl()
            fetcher.serve(url, aDocument(url, authMethod = "none"))

            // when
            val resolved = resolver.resolve(url)

            // then
            resolved.fetched.shouldBeTrue()
        }

        @Test
        fun `a copy fetched under a day ago is read as saved, not fetched`() {
            // given
            val url = aUrl()
            val saved = aCopy(url, fetchedAgo = Duration.ofDays(1).minusSeconds(1))
            fetcher.serve(url, aDocument(url, name = "Renamed"))

            // when
            val resolved = resolver.resolve(url)

            // then
            resolved.fetched.shouldBeFalse()
            resolved.client.id shouldBe saved.id
            resolved.client.name shouldBe saved.name
            fetcher.fetchesOf(url) shouldBe 0
        }

        @Test
        fun `a copy fetched a day ago is fetched again, and refreshed from the document`() {
            // given
            val url = aUrl()
            val saved = aCopy(url, fetchedAgo = Duration.ofDays(1))
            fetcher.serve(url, aDocument(url, name = "Renamed", redirects = listOf(OTHER)))

            // when
            val resolved = resolver.resolve(url)

            // then
            fetcher.fetchesOf(url) shouldBe 1
            resolved.fetched.shouldBeTrue()
            resolved.client.id shouldBe saved.id
            resolved.client.name.value shouldBe "Renamed"
            resolved.client.redirectUris.map { it.value } shouldContainExactly listOf(OTHER)
            resolved.client.fetchedAt shouldBe clock.instant()
            clients.findByClientId(url).shouldNotBeNull().name shouldBe saved.name
        }
    }

    @Nested
    inner class Unreadable {
        @Test
        fun `a document whose client_id isn't its own URL is unreadable`() {
            refusesDocument { url -> aDocument(url, clientId = "$url/other") }
        }

        @Test
        fun `a document with no redirect URIs is unreadable`() {
            refusesDocument { url -> aDocument(url, redirects = emptyList()) }
        }

        @Test
        fun `a document naming an auth method other than none is unreadable`() {
            refusesDocument { url -> aDocument(url, authMethod = "client_secret_basic") }
        }

        @Test
        fun `a document with a redirect URI lume doesn't take is unreadable`() {
            refusesDocument { url -> aDocument(url, redirects = listOf("http://agent.example/cb")) }
        }

        @Test
        fun `a document with over 10 redirect URIs is unreadable`() {
            refusesDocument { url ->
                aDocument(url, redirects = (1..11).map { "https://agent.example/cb/$it" })
            }
        }

        @Test
        fun `a document with a name lume doesn't take is unreadable`() {
            refusesDocument { url -> aDocument(url, name = "x".repeat(ClientName.MAX + 1)) }
        }

        @Test
        fun `a document that can't be fetched, with no copy, is unreadable`() {
            // given
            val url = aUrl()
            fetcher.fail(url)

            // when
            val refused = shouldThrow<Refused> { resolver.resolve(url) }

            // then
            refused.code.key shouldBe UNREADABLE
        }

        private fun refusesDocument(document: (ClientIdentifier) -> ClientMetadata) {
            // given
            val url = aUrl()
            fetcher.serve(url, document(url))

            // when
            val refused = shouldThrow<Refused> { resolver.resolve(url) }

            // then
            refused.code.key shouldBe UNREADABLE
        }
    }

    @Nested
    inner class FailingWithACopy {
        @Test
        fun `a fetch that fails serves a copy under 30 days old`() {
            // given
            val url = aUrl()
            val saved = aCopy(url, fetchedAgo = Duration.ofDays(30).minusSeconds(1))
            fetcher.fail(url)

            // when
            val resolved = resolver.resolve(url)

            // then
            fetcher.fetchesOf(url) shouldBe 1
            resolved.fetched.shouldBeFalse()
            resolved.client.id shouldBe saved.id
            resolved.client.name shouldBe saved.name
            resolved.client.redirectUris shouldBe saved.redirectUris
        }

        @Test
        fun `a document refused for what it says serves a copy under 30 days old`() {
            // given
            val url = aUrl()
            val saved = aCopy(url, fetchedAgo = Duration.ofDays(2))
            fetcher.serve(url, aDocument(url, name = "Renamed", authMethod = "private_key_jwt"))

            // when
            val resolved = resolver.resolve(url)

            // then
            resolved.fetched.shouldBeFalse()
            resolved.client.name shouldBe saved.name
            resolved.client.fetchedAt shouldBe saved.fetchedAt
        }

        @Test
        fun `a fetch that fails with a copy 30 days old is unreadable`() {
            // given
            val url = aUrl()
            aCopy(url, fetchedAgo = Duration.ofDays(30))
            fetcher.fail(url)

            // when
            val refused = shouldThrow<Refused> { resolver.resolve(url) }

            // then
            refused.code.key shouldBe UNREADABLE
        }
    }

    private fun aUrl() = ClientIdentifier.parse("https://agent.example/${UUID.randomUUID()}.json")

    private fun aCopy(
        url: ClientIdentifier,
        fetchedAgo: Duration,
    ): OAuthClient =
        clients.upsertDocument(
            OAuthClient.fromDocument(
                url,
                ClientName.of("Saved agent"),
                listOf(RedirectUri.of(CALLBACK)),
                clock.instant() - fetchedAgo,
            ),
        )

    private fun aDocument(
        url: ClientIdentifier,
        clientId: String = url.value,
        name: String? = "Test agent",
        redirects: List<String> = listOf(CALLBACK),
        authMethod: String? = null,
    ) = ClientMetadata(clientId, name, redirects, authMethod)

    private companion object {
        const val UNREADABLE = "identity.oauth_client.unreadable"
        const val CALLBACK = "https://agent.example/callback"
        const val OTHER = "http://127.0.0.1/callback"
    }
}
