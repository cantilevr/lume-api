package com.lumeserve.api.identity.internal.core.application.command

import com.lumeserve.api.identity.internal.core.application.command.StartAuthorization.AuthorizationStart
import com.lumeserve.api.identity.internal.core.application.command.StartAuthorization.BackToClient
import com.lumeserve.api.identity.internal.core.application.command.StartAuthorization.Started
import com.lumeserve.api.identity.internal.core.application.command.StartAuthorization.ToConsole
import com.lumeserve.api.identity.internal.core.application.port.ClientMetadata
import com.lumeserve.api.identity.internal.core.domain.Authorization
import com.lumeserve.api.identity.internal.core.domain.ClientDocument
import com.lumeserve.api.identity.internal.core.domain.ClientIdentifier
import com.lumeserve.api.identity.internal.core.domain.ClientName
import com.lumeserve.api.identity.internal.core.domain.OAuthClient
import com.lumeserve.api.identity.internal.core.domain.RedirectUri
import com.lumeserve.api.identity.testing.AgentBuilder
import com.lumeserve.api.identity.testing.AuthorizationRows
import com.lumeserve.api.identity.testing.ClientRows
import com.lumeserve.api.identity.testing.FakeClientMetadataFetcher
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.Pkce
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.security.AnonymousActor
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.TestClock
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import java.time.Duration
import java.util.UUID

@Import(IdentityFixtures::class)
class StartAuthorizationTest(
    dispatcher: Dispatcher,
    private val clock: TestClock,
    private val agents: AgentBuilder,
    private val authorizations: AuthorizationRows,
    private val clients: ClientRows,
    private val fetcher: FakeClientMetadataFetcher,
) : UseCaseTest(dispatcher, clock) {
    private val challenge = Pkce.challengeOf(Pkce.aVerifier()).value

    @Nested
    inner class AGoodRequest {
        @Test
        fun `keeps a registered client's request as pending for 10 minutes, outside any account`() {
            // given
            val client = agents.aClient()

            // when
            val start = start(client.clientId.value, state = "agent-state")

            // then
            val saved = startedAuthorization(start)
            saved.isPending(clock.instant()) shouldBe true
            saved.createdAt shouldBe clock.instant()
            saved.expiresAt shouldBe clock.instant() + Duration.ofMinutes(10)
            saved.request.clientId shouldBe client.clientId
            saved.request.clientName shouldBe client.name
            saved.request.document.shouldBeNull()
            saved.request.redirectUri.value shouldBe CALLBACK
            saved.request.codeChallenge.value shouldBe challenge
            saved.request.state shouldBe "agent-state"
        }

        @Test
        fun `a fetched document travels on the authorization, and no client is saved`() {
            // given
            val url = aUrl()
            fetcher.serve(url, ClientMetadata(url.value, "Claude", listOf(CALLBACK), null))

            // when
            val start = start(url.value)

            // then
            val saved = startedAuthorization(start)
            saved.request.clientId shouldBe url
            saved.request.clientName.value shouldBe "Claude"
            saved.request.document shouldBe
                ClientDocument(listOf(RedirectUri.of(CALLBACK)), clock.instant())
            clients.findByClientId(url).shouldBeNull()
        }

        @Test
        fun `a copy fetched under a day ago is used unchanged, with no document`() {
            // given
            val url = aUrl()
            val copy = aCopy(url, fetchedAgo = Duration.ofHours(1))

            // when
            val start = start(url.value)

            // then
            val saved = startedAuthorization(start)
            saved.request.clientName shouldBe copy.name
            saved.request.document.shouldBeNull()
            fetcher.fetchesOf(url) shouldBe 0
            clients.findByClientId(url).shouldNotBeNull().version shouldBe copy.version
        }

        @Test
        fun `a loopback redirect URI matches on any port, and is kept as sent`() {
            // given
            val client =
                agents.aClient(
                    redirectUris = listOf(RedirectUri.of("http://127.0.0.1/cb")),
                )

            // when
            val start = start(client.clientId.value, redirectUri = "http://127.0.0.1:53682/cb")

            // then
            startedAuthorization(start).request.redirectUri.value shouldBe
                "http://127.0.0.1:53682/cb"
        }

        @Test
        fun `a resource naming lume's MCP server is taken`() {
            // when
            val start = start(agents.aClient().clientId.value, resource = "$ISSUER/mcp")

            // then
            start.shouldBeInstanceOf<Started>()
        }

        @Test
        fun `a state of 1,000 characters is taken`() {
            // when
            val start = start(agents.aClient().clientId.value, state = "s".repeat(1_000))

            // then
            startedAuthorization(start).request.state shouldBe "s".repeat(1_000)
        }
    }

    @Test
    fun `aPendingAuthorization starts one pending, whose challenge its verifier meets`() {
        // when
        val pending = agents.aPendingAuthorization(agents.aClient())

        // then
        val saved = authorizations.find(pending.authorization.id).shouldNotBeNull()
        saved.isPending(clock.instant()) shouldBe true
        saved.request.codeChallenge.verifies(pending.verifier) shouldBe true
    }

    @Nested
    inner class GoesToConsole {
        @Test
        fun `no client_id is unknown`() {
            start(clientId = null) shouldBe ToConsole(UNKNOWN)
        }

        @Test
        fun `a client_id that's neither a URL nor a registered id is unknown`() {
            start(clientId = "not-a-client") shouldBe ToConsole(UNKNOWN)
        }

        @Test
        fun `a registered id no client has is unknown`() {
            start(clientId = "lume-client-${UUID.randomUUID()}") shouldBe ToConsole(UNKNOWN)
        }

        @Test
        fun `a metadata document that can't be fetched, with no recent copy, is unreadable`() {
            // given
            val url = aUrl()
            fetcher.fail(url)

            // when
            val start = start(url.value)

            // then
            start shouldBe ToConsole("identity.oauth_client.unreadable")
        }

        @Test
        fun `no redirect_uri is redirect_invalid`() {
            start(agents.aClient().clientId.value, redirectUri = null) shouldBe
                ToConsole(REDIRECT_INVALID)
        }

        @Test
        fun `a redirect URI the client doesn't list is redirect_invalid`() {
            // when
            val start =
                start(agents.aClient().clientId.value, redirectUri = "https://evil.example/cb")

            // then
            start shouldBe ToConsole(REDIRECT_INVALID)
        }

        @Test
        fun `an https redirect URI matches only exactly, not on another port`() {
            // when
            val start =
                start(
                    agents.aClient().clientId.value,
                    redirectUri = "https://agent.example:8443/callback",
                )

            // then
            start shouldBe ToConsole(REDIRECT_INVALID)
        }

        @Test
        fun `a client_id sent twice is unknown`() {
            // when
            val start = start(agents.aClient().clientId.value, duplicated = setOf("client_id"))

            // then
            start shouldBe ToConsole(UNKNOWN)
        }

        @Test
        fun `a redirect_uri sent twice is redirect_invalid`() {
            // when
            val start = start(agents.aClient().clientId.value, duplicated = setOf("redirect_uri"))

            // then
            start shouldBe ToConsole(REDIRECT_INVALID)
        }

        @Test
        fun `a bad client goes to Console even when everything else is wrong too`() {
            // when
            val start =
                start(
                    clientId = "not-a-client",
                    responseType = "token",
                    codeChallenge = null,
                    resource = "https://elsewhere.example/mcp",
                )

            // then
            start shouldBe ToConsole(UNKNOWN)
        }
    }

    @Nested
    inner class GoesBackToTheAgent {
        @Test
        fun `a response type other than code is unsupported_response_type, with the state`() {
            backToClient(responseType = "token") shouldBe
                BackToClient(RedirectUri.of(CALLBACK), "unsupported_response_type", STATE)
        }

        @Test
        fun `no code_challenge is invalid_request`() {
            backToClient(codeChallenge = null).error shouldBe "invalid_request"
        }

        @Test
        fun `a code_challenge not in S256's form is invalid_request`() {
            backToClient(codeChallenge = "too-short").error shouldBe "invalid_request"
        }

        @Test
        fun `a plain code_challenge_method is invalid_request`() {
            backToClient(codeChallengeMethod = "plain").error shouldBe "invalid_request"
        }

        @Test
        fun `no code_challenge_method, which means plain, is invalid_request`() {
            backToClient(codeChallengeMethod = null).error shouldBe "invalid_request"
        }

        @Test
        fun `a state over 1,000 characters is invalid_request, and sent back`() {
            // given
            val state = "s".repeat(1_001)

            // when
            val back = backToClient(state = state)

            // then
            back shouldBe BackToClient(RedirectUri.of(CALLBACK), "invalid_request", state)
        }

        @Test
        fun `a state with a character outside printable ASCII is invalid_request`() {
            backToClient(state = "a\u0000b").error shouldBe "invalid_request"
        }

        @Test
        fun `no response_type is unsupported_response_type`() {
            backToClient(responseType = null).error shouldBe "unsupported_response_type"
        }

        @Test
        fun `a resource other than lume's MCP server is invalid_target`() {
            backToClient(resource = "https://elsewhere.example/mcp").error shouldBe "invalid_target"
        }

        @Test
        fun `a response_type sent twice is unsupported_response_type`() {
            backToClient(duplicated = setOf("response_type")).error shouldBe
                "unsupported_response_type"
        }

        @Test
        fun `a code_challenge or its method sent twice is invalid_request`() {
            backToClient(duplicated = setOf("code_challenge")).error shouldBe "invalid_request"
            backToClient(duplicated = setOf("code_challenge_method")).error shouldBe
                "invalid_request"
        }

        @Test
        fun `a state sent twice is invalid_request, and no state is sent back`() {
            backToClient(duplicated = setOf("state")) shouldBe
                BackToClient(RedirectUri.of(CALLBACK), "invalid_request", null)
        }

        @Test
        fun `a resource sent twice is invalid_target`() {
            backToClient(duplicated = setOf("resource")).error shouldBe "invalid_target"
        }

        @Test
        fun `goes to the redirect URI as sent, a loopback one's port included`() {
            // given
            val client =
                agents.aClient(
                    redirectUris = listOf(RedirectUri.of("http://localhost/cb")),
                )

            // when
            val back =
                start(
                    client.clientId.value,
                    redirectUri = "http://localhost:4000/cb",
                    responseType = "token",
                )

            // then
            back.shouldBeInstanceOf<BackToClient>().redirectUri.value shouldBe
                "http://localhost:4000/cb"
        }

        @Suppress("LongParameterList")
        private fun backToClient(
            responseType: String? = "code",
            codeChallenge: String? = challenge,
            codeChallengeMethod: String? = "S256",
            state: String? = STATE,
            resource: String? = null,
            duplicated: Set<String> = emptySet(),
        ): BackToClient =
            start(
                agents.aClient().clientId.value,
                responseType = responseType,
                codeChallenge = codeChallenge,
                codeChallengeMethod = codeChallengeMethod,
                state = state,
                resource = resource,
                duplicated = duplicated,
            ).shouldBeInstanceOf<BackToClient>()
    }

    @Suppress("LongParameterList")
    private fun start(
        clientId: String?,
        redirectUri: String? = CALLBACK,
        responseType: String? = "code",
        codeChallenge: String? = challenge,
        codeChallengeMethod: String? = "S256",
        state: String? = null,
        resource: String? = null,
        duplicated: Set<String> = emptySet(),
    ): AuthorizationStart =
        send(
            StartAuthorization.Command(
                clientId,
                redirectUri,
                responseType,
                codeChallenge,
                codeChallengeMethod,
                state,
                resource,
                duplicated,
            ),
            by = AnonymousActor,
        )

    private fun startedAuthorization(start: AuthorizationStart): Authorization =
        authorizations
            .find(start.shouldBeInstanceOf<Started>().authorization)
            .shouldNotBeNull()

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

    private companion object {
        const val ISSUER = "https://api.lumeserve.test"
        const val CALLBACK = "https://agent.example/callback"
        const val STATE = "agent-state"
        const val UNKNOWN = "identity.oauth_client.unknown"
        const val REDIRECT_INVALID = "identity.oauth_client.redirect_invalid"
    }
}
