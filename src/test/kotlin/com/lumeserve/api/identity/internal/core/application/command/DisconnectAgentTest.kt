package com.lumeserve.api.identity.internal.core.application.command

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.identity.internal.core.application.service.OAuthTokenReader
import com.lumeserve.api.identity.internal.core.domain.ConnectionEndReason
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenKind
import com.lumeserve.api.identity.testing.AgentBuilder
import com.lumeserve.api.identity.testing.ConnectionRows
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.OAuthTokenRows
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.TestAgent
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.NotAllowed
import com.lumeserve.api.platform.error.NotFound
import com.lumeserve.api.platform.error.Refused
import com.lumeserve.api.platform.security.Actor
import com.lumeserve.api.platform.security.AgentActor
import com.lumeserve.api.platform.security.AnonymousActor
import com.lumeserve.api.platform.security.ConnectionId
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.shared.AccountId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import java.util.UUID

@Import(IdentityFixtures::class, AccountFixtures::class)
class DisconnectAgentTest(
    dispatcher: Dispatcher,
    private val clock: TestClock,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val agents: AgentBuilder,
    private val connections: ConnectionRows,
    private val tokens: OAuthTokenRows,
    private val reader: OAuthTokenReader,
) : UseCaseTest(dispatcher, clock) {
    private val account by lazy { accounts.anAccount().id }
    private val owner by lazy { people.anOwner(account) }

    @Test
    fun `an owner disconnects another owner's agent, ending it and deleting its tokens`() {
        // given
        val ana = people.anOwner(account)
        val agent = agents.aConnection(account, ana)

        // when
        disconnect(agent.connection.id)

        // then
        val connection = connections.find(account, agent.connection.id).shouldNotBeNull()
        connection.endedAt shouldBe clock.instant()
        connection.endReason shouldBe ConnectionEndReason.DISCONNECTED
        tokens.findByHash(agent.access.hash(), OAuthTokenKind.ACCESS).shouldBeNull()
        tokens.findByHash(agent.refresh.hash(), OAuthTokenKind.REFRESH).shouldBeNull()
    }

    @Test
    fun `the agent's next call and its next refresh are refused`() {
        // given
        val agent = agents.aConnection(account, owner)

        // when
        disconnect(agent.connection.id)

        // then
        reader.active(agent.access).shouldBeNull()
        refusal { refresh(agent) } shouldBe "identity.oauth_token.invalid"
    }

    @Test
    fun `an agent that has already ended changes nothing`() {
        // given
        val agent = agents.aConnection(account, owner)
        agents.endConnection(agent, ConnectionEndReason.REVOKED)
        val ended = connections.find(account, agent.connection.id).shouldNotBeNull()

        // when
        disconnect(agent.connection.id)

        // then
        val connection = connections.find(account, agent.connection.id).shouldNotBeNull()
        connection.endedAt shouldBe ended.endedAt
        connection.endReason shouldBe ConnectionEndReason.REVOKED
        connection.version shouldBe ended.version
    }

    @Test
    fun `an unknown agent is not found`() {
        // when
        val refused = shouldThrow<NotFound> { disconnect(ConnectionId(UUID.randomUUID())) }

        // then
        refused.code.key shouldBe "identity.agent.not_found"
    }

    @Test
    fun `another account's agent is not found, and stays connected`() {
        // given
        val other = accounts.anAccount().id
        val theirs = agents.aConnection(other, people.anOwner(other))

        // when
        val refused = shouldThrow<NotFound> { disconnect(theirs.connection.id) }

        // then
        refused.code.key shouldBe "identity.agent.not_found"
        connections
            .find(other, theirs.connection.id)
            .shouldNotBeNull()
            .endedAt
            .shouldBeNull()
        tokens.findByHash(theirs.access.hash(), OAuthTokenKind.ACCESS).shouldNotBeNull()
    }

    @Test
    fun `refuses someone who isn't an owner of the account`() {
        // given
        val agent = agents.aConnection(account, owner)

        // when / then
        shouldThrow<NotAllowed> { disconnect(agent.connection.id, by = people.aPerson().actor) }
    }

    @Test
    fun `refuses an owner of another account`() {
        // given
        val agent = agents.aConnection(account, owner)
        val elsewhere = people.anOwner(accounts.anAccount().id)

        // when / then
        shouldThrow<NotAllowed> { disconnect(agent.connection.id, by = elsewhere.actor) }
    }

    @Test
    fun `refuses an agent, even its own connection`() {
        // given
        val agent = agents.aConnection(account, owner)
        val actor = AgentActor(owner.person.id, account, agent.connection.id, agent.client.id)

        // when / then
        shouldThrow<NotAllowed> { disconnect(agent.connection.id, by = actor) }
    }

    private fun disconnect(
        connection: ConnectionId,
        by: Actor = owner.actor,
    ) = send(DisconnectAgent.Command(account, connection), by)

    private fun refresh(agent: TestAgent) =
        send(
            RefreshTokens.Command(agent.refresh, agent.client.clientId.value, null),
            by = AnonymousActor,
        )

    private fun refusal(call: () -> Any): String = shouldThrow<Refused> { call() }.code.key
}
