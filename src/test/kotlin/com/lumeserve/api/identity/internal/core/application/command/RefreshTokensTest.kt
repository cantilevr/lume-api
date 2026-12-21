package com.lumeserve.api.identity.internal.core.application.command

import com.lumeserve.api.identity.internal.core.application.service.IssuedTokens
import com.lumeserve.api.identity.internal.core.domain.ConnectionEndReason
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenKind
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenValue
import com.lumeserve.api.identity.testing.AgentBuilder
import com.lumeserve.api.identity.testing.ConnectionRows
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.OAuthTokenRows
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.TestAgent
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.Refused
import com.lumeserve.api.platform.error.TryLater
import com.lumeserve.api.platform.security.AnonymousActor
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.shared.AccountId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.micrometer.core.instrument.MeterRegistry
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.context.annotation.Import
import java.time.Duration
import java.util.UUID

@Import(IdentityFixtures::class, CommandRows::class)
class RefreshTokensTest(
    dispatcher: Dispatcher,
    private val clock: TestClock,
    private val people: PersonBuilder,
    private val agents: AgentBuilder,
    private val connections: ConnectionRows,
    private val tokens: OAuthTokenRows,
    private val commands: CommandRows,
    private val meters: MeterRegistry,
) : UseCaseTest(dispatcher, clock) {
    private val account = AccountId(UUID.randomUUID())
    private val owner by lazy { people.anOwner(account) }

    @Test
    fun `answers a new pair, rotating the token sent, the new one for 30 days from now`() {
        // given
        val agent = agents.aConnection(account, owner)

        // when
        val issued = refresh(agent)

        // then
        issued.expiresIn shouldBe Duration.ofHours(1)
        tokens
            .findByHash(
                agent.refresh.hash(),
                OAuthTokenKind.REFRESH,
            ).shouldNotBeNull()
            .rotatedAt shouldBe
            clock.instant()
        val access =
            tokens
                .findByHash(
                    issued.access.hash(),
                    OAuthTokenKind.ACCESS,
                ).shouldNotBeNull()
        access.connection shouldBe agent.connection.id
        access.expiresAt shouldBe clock.instant() + Duration.ofHours(1)
        val refresh =
            tokens.findByHash(issued.refresh.hash(), OAuthTokenKind.REFRESH).shouldNotBeNull()
        refresh.connection shouldBe agent.connection.id
        refresh.expiresAt shouldBe clock.instant() + Duration.ofDays(30)
    }

    @Test
    fun `the new refresh token refreshes in turn`() {
        // given
        val agent = agents.aConnection(account, owner)
        val first = refresh(agent)

        // when
        val second = refresh(agent, first.refresh)

        // then
        tokens.findByHash(second.refresh.hash(), OAuthTokenKind.REFRESH).shouldNotBeNull()
    }

    @Test
    fun `takes a resource naming lume's MCP server`() {
        // given
        val agent = agents.aConnection(account, owner)

        // when
        val issued = refresh(agent, resource = "$ISSUER/mcp")

        // then
        tokens.findByHash(issued.access.hash(), OAuthTokenKind.ACCESS).shouldNotBeNull()
    }

    @Test
    fun `refuses a resource naming another server, leaving the token live`() {
        // given
        val agent = agents.aConnection(account, owner)

        // when
        val refused = refusal { refresh(agent, resource = "https://other.example/mcp") }

        // then
        refused shouldBe "identity.oauth_request.resource_invalid"
        tokens
            .findByHash(
                agent.refresh.hash(),
                OAuthTokenKind.REFRESH,
            ).shouldNotBeNull()
            .rotatedAt
            .shouldBeNull()
    }

    @Test
    fun `refuses a client_id no client has as unknown`() {
        // given
        val agent = agents.aConnection(account, owner)

        // when
        val unregistered = refusal { refresh(agent, clientId = "lume-client-${UUID.randomUUID()}") }
        val notAnId = refusal { refresh(agent, clientId = "not a client") }

        // then
        unregistered shouldBe "identity.oauth_client.unknown"
        notAnId shouldBe "identity.oauth_client.unknown"
    }

    @Test
    fun `refuses a token no refresh token has`() {
        // given
        val agent = agents.aConnection(account, owner)

        // when
        val refused = refusal { refresh(agent, OAuthTokenValue.generate(OAuthTokenKind.REFRESH)) }

        // then
        refused shouldBe "identity.oauth_token.invalid"
    }

    @Test
    fun `refuses an access token's secret sent as a refresh token`() {
        // given
        val agent = agents.aConnection(account, owner)
        val asRefresh =
            OAuthTokenValue
                .parse(
                    OAuthTokenKind.REFRESH.prefix + agent.access.token.value,
                ).shouldNotBeNull()

        // when
        val refused = refusal { refresh(agent, asRefresh) }

        // then
        refused shouldBe "identity.oauth_token.invalid"
    }

    @Test
    fun `refuses another known client's token, leaving its connection`() {
        // given
        val agent = agents.aConnection(account, owner)
        val other = agents.aClient()

        // when
        val refused = refusal { refresh(agent, clientId = other.clientId.value) }

        // then
        refused shouldBe "identity.oauth_token.invalid"
        connections
            .find(account, agent.connection.id)
            .shouldNotBeNull()
            .endedAt
            .shouldBeNull()
        tokens
            .findByHash(
                agent.refresh.hash(),
                OAuthTokenKind.REFRESH,
            ).shouldNotBeNull()
            .rotatedAt
            .shouldBeNull()
    }

    @Test
    fun `refuses a token whose connection ended, keeping the reason it ended with`() {
        // given
        val agent = agents.aConnection(account, owner)
        agents.endConnection(agent, ConnectionEndReason.DISCONNECTED)

        // when
        val refused = refusal { refresh(agent) }

        // then
        refused shouldBe "identity.oauth_token.invalid"
        connections.find(account, agent.connection.id).shouldNotBeNull().endReason shouldBe
            ConnectionEndReason.DISCONNECTED
    }

    @Test
    fun `a person no longer in the account has the connection ended as membership gone`() {
        // given
        val agent = agents.aConnection(account, owner)
        people.removeMembership(account, owner)

        // when
        val refused = refusal { refresh(agent) }

        // then
        refused shouldBe "identity.oauth_token.invalid"
        val connection = connections.find(account, agent.connection.id).shouldNotBeNull()
        connection.endedAt shouldBe clock.instant()
        connection.endReason shouldBe ConnectionEndReason.MEMBERSHIP_GONE
        tokens.findByHash(agent.refresh.hash(), OAuthTokenKind.REFRESH).shouldBeNull()
        tokens.findByHash(agent.access.hash(), OAuthTokenKind.ACCESS).shouldBeNull()
        loggedActorKind() shouldBe "anonymous"
    }

    @Test
    fun `a token rotated under 10 seconds ago is refused, and the connection and new pair stay`() {
        // given
        val agent = agents.aConnection(account, owner)
        val issued = refresh(agent)

        // when
        val refused = refusal { refresh(agent) }

        // then
        refused shouldBe "identity.oauth_token.invalid"
        connections
            .find(account, agent.connection.id)
            .shouldNotBeNull()
            .endedAt
            .shouldBeNull()
        refresh(agent, issued.refresh)
    }

    @Nested
    @Isolated
    inner class `As time passes` {
        @Test
        fun `a token rotated 10 seconds ago or more ends the connection as refresh reused`() {
            // given
            val agent = agents.aConnection(account, owner)
            val issued = refresh(agent)
            clock.advance(OAUTH_REUSE_GRACE)

            // when
            val refused = refusal { refresh(agent) }

            // then
            refused shouldBe "identity.oauth_token.invalid"
            val connection = connections.find(account, agent.connection.id).shouldNotBeNull()
            connection.endedAt shouldBe clock.instant()
            connection.endReason shouldBe ConnectionEndReason.REFRESH_REUSED
            tokens.findByHash(issued.refresh.hash(), OAuthTokenKind.REFRESH).shouldBeNull()
            tokens.findByHash(issued.access.hash(), OAuthTokenKind.ACCESS).shouldBeNull()
            loggedActorKind() shouldBe "anonymous"
        }

        @Test
        fun `refuses an expired token, leaving its connection`() {
            // given
            val agent = agents.aConnection(account, owner)
            clock.advance(Duration.ofDays(30))

            // when
            val refused = refusal { refresh(agent) }

            // then
            refused shouldBe "identity.oauth_token.invalid"
            connections
                .find(account, agent.connection.id)
                .shouldNotBeNull()
                .endedAt
                .shouldBeNull()
        }

        // The only test that goes over the limit, so lume.limit.refused moves for it alone.
        @Test
        fun `over 60 in the hour on one connection is refused and counted, another passes`() {
            // given
            val agent = agents.aConnection(account, owner)
            val another = agents.aConnection(account, owner)
            var refresh = agent.refresh
            repeat(LIMIT) { refresh = refresh(agent, refresh).refresh }
            val counted = refusedCount()

            // when
            val failure = shouldThrow<TryLater> { refresh(agent, refresh) }
            val passed = refresh(another)

            // then
            failure.code.key shouldBe "request.too_many"
            (failure.retryAfter.seconds > 0) shouldBe true
            refusedCount() shouldBe counted + 1
            tokens
                .findByHash(
                    refresh.hash(),
                    OAuthTokenKind.REFRESH,
                ).shouldNotBeNull()
                .rotatedAt
                .shouldBeNull()
            tokens.findByHash(passed.refresh.hash(), OAuthTokenKind.REFRESH).shouldNotBeNull()
        }
    }

    private fun refresh(
        agent: TestAgent,
        token: OAuthTokenValue = agent.refresh,
        clientId: String = agent.client.clientId.value,
        resource: String? = null,
    ): IssuedTokens = send(RefreshTokens.Command(token, clientId, resource), by = AnonymousActor)

    private fun refusal(refresh: () -> IssuedTokens): String =
        shouldThrow<Refused> {
            refresh()
        }.code.key

    private fun loggedActorKind(): String =
        commands
            .ids(account)
            .mapNotNull { commands.logged(account, CommandId(it)) }
            .single { it.name == "identity:oauth-tokens:issue" }
            .actorKind

    private fun refusedCount(): Double =
        meters
            .find("lume.limit.refused")
            .tag("rule", "agent-refreshes")
            .counter()
            ?.count() ?: 0.0

    private companion object {
        const val ISSUER = "https://api.lumeserve.test"
        const val LIMIT = 60
        val OAUTH_REUSE_GRACE: Duration = Duration.ofSeconds(10)
    }
}
