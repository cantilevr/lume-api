package com.lumeserve.api.identity.internal.adapter.security

import com.lumeserve.api.identity.internal.core.domain.OAuthTokenKind
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenValue
import com.lumeserve.api.identity.testing.AdminKey
import com.lumeserve.api.identity.testing.AgentBuilder
import com.lumeserve.api.identity.testing.AgentCallController
import com.lumeserve.api.identity.testing.DeclaredTestPermissions
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.OAuthTokenRows
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.SessionBuilder
import com.lumeserve.api.identity.testing.TestAgent
import com.lumeserve.api.platform.mcp.ToolResult
import com.lumeserve.api.platform.security.AgentActor
import com.lumeserve.api.platform.security.AnonymousActor
import com.lumeserve.api.platform.testing.McpTest
import com.lumeserve.api.platform.testing.fixtures.CallController
import com.lumeserve.api.platform.testing.fixtures.CallSeen
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.platform.testing.fixtures.module.AddWidgetTool
import com.lumeserve.api.platform.testing.fixtures.module.TestTools
import com.lumeserve.api.platform.testing.fixtures.module.TestUseCases
import com.lumeserve.api.shared.AccountId
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.context.annotation.Import
import org.springframework.http.HttpHeaders
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.expectBody
import java.time.Duration
import java.util.UUID
import java.util.function.Consumer

@Import(
    IdentityFixtures::class,
    DeclaredTestPermissions::class,
    TestUseCases::class,
    TestTools::class,
    CallController::class,
    AgentCallController::class,
)
class AgentChainTest(
    client: RestTestClient,
    private val clock: TestClock,
    private val people: PersonBuilder,
    private val signedIn: SessionBuilder,
    private val agents: AgentBuilder,
    private val tokens: OAuthTokenRows,
) : McpTest(client) {
    private val account = AccountId(UUID.randomUUID())
    private val owner by lazy { people.anOwner(account) }

    @Nested
    inner class `On mcp` {
        @Test
        fun `a live access token makes the caller its agent`() {
            // given
            val agent = agents.aConnection(account, owner)

            // when
            val response = addWidget(agents.connected(agent))

            // then
            response.seenActor() shouldBe actorOf(agent).toString()
        }

        @Test
        fun `the bearer scheme is read in any case`() {
            // given
            val agent = agents.aConnection(account, owner)

            // when
            val response = addWidget(bearer("bearer", agent.access.value))

            // then
            response.seenActor() shouldBe actorOf(agent).toString()
        }

        @Test
        fun `no token is refused with the challenge`() {
            // when
            val response = mcp {}

            // then
            response.challenged(invalidToken = false)
        }

        @Test
        fun `a session's token is refused with the challenge`() {
            // given
            val token = signedIn.signIn(owner)

            // when
            val response = mcp(bearer("Bearer", token.value))

            // then
            response.challenged(invalidToken = false)
        }

        @Test
        fun `a refresh token is refused with the challenge`() {
            // given
            val agent = agents.aConnection(account, owner)

            // when
            val response = mcp(bearer("Bearer", agent.refresh.value))

            // then
            response.challenged(invalidToken = false)
        }

        @Test
        fun `the session cookie never reaches it`() {
            // given
            val token = signedIn.signIn(owner)

            // when
            val response = mcp(SessionBuilder.withCookie(token))

            // then
            response.challenged(invalidToken = false)
        }

        @Test
        fun `an access token no connection has is refused as invalid`() {
            // when
            val response =
                mcp(bearer("Bearer", OAuthTokenValue.generate(OAuthTokenKind.ACCESS).value))

            // then
            response.challenged(invalidToken = true)
        }

        @Test
        fun `an access token whose connection ended is refused as invalid`() {
            // given
            val agent = agents.aConnection(account, owner)
            agents.endConnection(agent)

            // when
            val response = mcp(agents.connected(agent))

            // then
            response.challenged(invalidToken = true)
        }
    }

    @Nested
    @Isolated
    inner class `As time passes` {
        @Test
        fun `an expired access token is refused as invalid`() {
            // given
            val agent = agents.aConnection(account, owner)

            // when
            clock.advance(Duration.ofHours(1))
            val response = mcp(agents.connected(agent))

            // then
            response.challenged(invalidToken = true)
        }

        @Test
        fun `a token's use is recorded at first, then at most once an hour`() {
            // given
            val agent = agents.aConnection(account, owner)
            clock.advance(Duration.ofMinutes(1))
            val firstUse = clock.now()

            // when
            listTools(agent.access.value)
            clock.advance(Duration.ofMinutes(58))
            listTools(agent.access.value)

            // then
            lastUseOf(agent) shouldBe firstUse
        }
    }

    @Nested
    inner class `Outside mcp` {
        @Test
        fun `an agent's access token is refused on the everything-else chain`() {
            // given
            val agent = agents.aConnection(account, owner)

            // when
            val response =
                client
                    .get()
                    .uri(FIXTURE_CALL)
                    .headers(agents.connected(agent))
                    .exchange()

            // then
            response.expectStatus().isUnauthorized
            response.expectBody().jsonPath("$.code").isEqualTo("auth.required")
            response.expectHeader().doesNotExist(HttpHeaders.WWW_AUTHENTICATE)
        }

        @ParameterizedTest
        @ValueSource(strings = [AgentCallController.OAUTH, AgentCallController.WELL_KNOWN])
        fun `oauth and well-known take a call with no credentials as anonymous`(path: String) {
            // when
            val response = get(path) {}

            // then
            response.seenActor() shouldBe AnonymousActor.toString()
        }

        @ParameterizedTest
        @ValueSource(strings = [AgentCallController.OAUTH, AgentCallController.WELL_KNOWN])
        fun `oauth and well-known take any credentials as anonymous`(path: String) {
            // given
            val agent = agents.aConnection(account, owner)
            val session = signedIn.signIn(owner)

            // when
            val responses =
                listOf(
                    get(path, agents.connected(agent)),
                    get(path, SessionBuilder.withCookie(session)),
                    get(path, bearer("Bearer", "nonsense")),
                    get(path) { it.set(AdminKey.HEADER, "any key") },
                )

            // then
            responses.forEach { it.seenActor() shouldBe AnonymousActor.toString() }
        }
    }

    private fun mcp(headers: Consumer<HttpHeaders>): RestTestClient.ResponseSpec =
        send(LIST, emptyMap(), headers)

    private fun addWidget(headers: Consumer<HttpHeaders>): ToolResult =
        toolResultOf(
            send(
                CALL,
                mapOf("name" to AddWidgetTool.NAME, "arguments" to WIDGET),
                headers,
                AddWidgetTool.NAME,
            ),
        )

    private fun get(
        path: String,
        headers: Consumer<HttpHeaders>,
    ): RestTestClient.ResponseSpec =
        client
            .get()
            .uri(path)
            .headers(headers)
            .exchange()

    private fun bearer(
        scheme: String,
        value: String,
    ): Consumer<HttpHeaders> = Consumer { it.set(HttpHeaders.AUTHORIZATION, "$scheme $value") }

    private fun actorOf(agent: TestAgent) =
        AgentActor(owner.person.id, account, agent.connection.id, agent.client.id)

    private fun lastUseOf(agent: TestAgent) =
        tokens
            .findByHash(agent.access.hash(), OAuthTokenKind.ACCESS)
            .shouldNotBeNull()
            .lastUsedAt

    private fun ToolResult.seenActor(): Any? = (this as ToolResult.Answered).structured["actor"]

    private fun RestTestClient.ResponseSpec.seenActor(): String? =
        expectStatus()
            .isOk
            .expectBody<CallSeen>()
            .returnResult()
            .responseBody
            ?.actor

    private fun RestTestClient.ResponseSpec.challenged(invalidToken: Boolean) {
        val metadata = "resource_metadata=\"$ISSUER/.well-known/oauth-protected-resource/mcp\""
        expectStatus().isUnauthorized
        expectHeader().valueEquals(
            HttpHeaders.WWW_AUTHENTICATE,
            if (invalidToken) "Bearer error=\"invalid_token\", $metadata" else "Bearer $metadata",
        )
        expectBody().jsonPath("$.code").isEqualTo("auth.required")
    }

    private companion object {
        const val FIXTURE_CALL = "/fixture/call"
        const val ISSUER = "https://api.lumeserve.test"
        val WIDGET = mapOf("label" to "a widget")
    }
}
