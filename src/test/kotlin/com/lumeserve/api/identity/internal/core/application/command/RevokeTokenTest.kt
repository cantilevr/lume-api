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
import com.lumeserve.api.platform.security.AnonymousActor
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.shared.AccountId
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.context.annotation.Import
import java.time.Duration
import java.util.UUID

@Import(IdentityFixtures::class, CommandRows::class)
class RevokeTokenTest(
    dispatcher: Dispatcher,
    private val clock: TestClock,
    private val people: PersonBuilder,
    private val agents: AgentBuilder,
    private val connections: ConnectionRows,
    private val tokens: OAuthTokenRows,
    private val commands: CommandRows,
) : UseCaseTest(dispatcher, clock) {
    private val account = AccountId(UUID.randomUUID())
    private val owner by lazy { people.anOwner(account) }

    @Test
    fun `a live access token ends its connection as revoked, deleting both tokens`() {
        // given
        val agent = agents.aConnection(account, owner)

        // when
        revoke(agent, agent.access)

        // then
        isRevoked(agent)
    }

    @Test
    fun `a live refresh token ends its connection as revoked, deleting both tokens`() {
        // given
        val agent = agents.aConnection(account, owner)

        // when
        revoke(agent, agent.refresh)

        // then
        isRevoked(agent)
    }

    @Test
    fun `ending the connection is logged under its account, by the anonymous actor`() {
        // given
        val agent = agents.aConnection(account, owner)

        // when
        revoke(agent, agent.refresh)

        // then
        commands
            .ids(account)
            .mapNotNull { commands.logged(account, CommandId(it)) }
            .single { it.name == "identity:oauth-tokens:revoke" }
            .actorKind shouldBe "anonymous"
    }

    @Test
    fun `a rotated refresh token changes nothing, and the new pair stays`() {
        // given
        val agent = agents.aConnection(account, owner)
        val issued = refresh(agent)

        // when
        revoke(agent, agent.refresh)

        // then
        isLive(agent)
        tokens.findByHash(issued.access.hash(), OAuthTokenKind.ACCESS).shouldNotBeNull()
        tokens.findByHash(issued.refresh.hash(), OAuthTokenKind.REFRESH).shouldNotBeNull()
    }

    @Test
    fun `an unknown access token changes nothing`() {
        // given
        val agent = agents.aConnection(account, owner)

        // when
        revoke(agent, OAuthTokenValue.generate(OAuthTokenKind.ACCESS))

        // then
        isLive(agent)
        loggedNothing()
    }

    @Test
    fun `an unknown refresh token changes nothing`() {
        // given
        val agent = agents.aConnection(account, owner)

        // when
        revoke(agent, OAuthTokenValue.generate(OAuthTokenKind.REFRESH))

        // then
        isLive(agent)
        loggedNothing()
    }

    @Test
    fun `no token, as one not of a token's form, changes nothing`() {
        // given
        val agent = agents.aConnection(account, owner)

        // when
        revoke(agent, null)

        // then
        isLive(agent)
        loggedNothing()
    }

    @Test
    fun `an access token's secret sent as a refresh token changes nothing`() {
        // given
        val agent = agents.aConnection(account, owner)
        val asRefresh =
            OAuthTokenValue
                .parse(OAuthTokenKind.REFRESH.prefix + agent.access.token.value)
                .shouldNotBeNull()

        // when
        revoke(agent, asRefresh)

        // then
        isLive(agent)
    }

    @Test
    fun `another known client's token changes nothing`() {
        // given
        val agent = agents.aConnection(account, owner)
        val other = agents.aClient()

        // when
        revoke(agent, agent.access, other.clientId.value)
        revoke(agent, agent.refresh, other.clientId.value)

        // then
        isLive(agent)
    }

    @Test
    fun `a client_id no client has changes nothing`() {
        // given
        val agent = agents.aConnection(account, owner)

        // when
        revoke(agent, agent.access, "lume-client-${UUID.randomUUID()}")

        // then
        isLive(agent)
    }

    @Test
    fun `a client_id not of a client's form changes nothing`() {
        // given
        val agent = agents.aConnection(account, owner)

        // when
        revoke(agent, agent.access, "not a client")

        // then
        isLive(agent)
    }

    @Test
    fun `a token whose connection ended changes nothing, keeping the reason it ended with`() {
        // given
        val agent = agents.aConnection(account, owner)
        agents.endConnection(agent, ConnectionEndReason.DISCONNECTED)

        // when
        revoke(agent, agent.access)

        // then
        connections.find(account, agent.connection.id).shouldNotBeNull().endReason shouldBe
            ConnectionEndReason.DISCONNECTED
    }

    @Nested
    @Isolated
    inner class `As time passes` {
        @Test
        fun `an expired access token changes nothing`() {
            // given
            val agent = agents.aConnection(account, owner)
            clock.advance(Duration.ofHours(1))

            // when
            revoke(agent, agent.access)

            // then
            isLive(agent)
        }

        @Test
        fun `an expired refresh token changes nothing`() {
            // given
            val agent = agents.aConnection(account, owner)
            clock.advance(Duration.ofDays(30))

            // when
            revoke(agent, agent.refresh)

            // then
            isLive(agent)
        }
    }

    private fun isRevoked(agent: TestAgent) {
        val connection = connections.find(account, agent.connection.id).shouldNotBeNull()
        connection.endedAt shouldBe clock.instant()
        connection.endReason shouldBe ConnectionEndReason.REVOKED
        tokens.findByHash(agent.access.hash(), OAuthTokenKind.ACCESS).shouldBeNull()
        tokens.findByHash(agent.refresh.hash(), OAuthTokenKind.REFRESH).shouldBeNull()
    }

    private fun isLive(agent: TestAgent) {
        connections
            .find(account, agent.connection.id)
            .shouldNotBeNull()
            .endedAt
            .shouldBeNull()
        tokens.findByHash(agent.access.hash(), OAuthTokenKind.ACCESS).shouldNotBeNull()
        tokens.findByHash(agent.refresh.hash(), OAuthTokenKind.REFRESH).shouldNotBeNull()
    }

    private fun loggedNothing() {
        commands
            .ids(account)
            .mapNotNull { commands.logged(account, CommandId(it)) }
            .filter { it.name == "identity:oauth-tokens:revoke" }
            .shouldBeEmpty()
    }

    private fun revoke(
        agent: TestAgent,
        token: OAuthTokenValue?,
        clientId: String = agent.client.clientId.value,
    ) = send(RevokeToken.Command(token, clientId), by = AnonymousActor)

    private fun refresh(agent: TestAgent): IssuedTokens =
        send(
            RefreshTokens.Command(agent.refresh, agent.client.clientId.value, null),
            by = AnonymousActor,
        )
}
