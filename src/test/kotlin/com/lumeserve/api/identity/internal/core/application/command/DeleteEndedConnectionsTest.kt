package com.lumeserve.api.identity.internal.core.application.command

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.identity.internal.core.application.port.ConnectionRepository
import com.lumeserve.api.identity.internal.core.domain.Connection
import com.lumeserve.api.identity.internal.core.domain.ConnectionEndReason
import com.lumeserve.api.identity.internal.core.domain.OAuthClient
import com.lumeserve.api.identity.internal.core.domain.OAuthToken
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenId
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenKind
import com.lumeserve.api.identity.internal.core.domain.Token
import com.lumeserve.api.identity.testing.AgentBuilder
import com.lumeserve.api.identity.testing.ConnectionRows
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.SweptRows
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.security.ConnectionId
import com.lumeserve.api.platform.security.SystemActor
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.UuidV7
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.context.annotation.Import
import java.time.Duration
import java.time.Instant

@Isolated
@Import(IdentityFixtures::class, AccountFixtures::class, CommandRows::class)
class DeleteEndedConnectionsTest(
    dispatcher: Dispatcher,
    private val clock: TestClock,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val agents: AgentBuilder,
    private val connections: ConnectionRows,
    private val commands: CommandRows,
    private val rows: SweptRows,
) : UseCaseTest(dispatcher, clock) {
    private val cutoff get() = clock.now() - Connection.KEPT_INACTIVE

    @Test
    fun `deletes connections ended or inactive for 30 days, and nothing else`() {
        // given
        val account = accounts.anAccount().id
        val client = agents.aClient()
        val gone =
            listOf(
                anEnded(account, client, ended = cutoff),
                anExchanged(account, client, latestExpires = cutoff),
                aConnection(account, client, created = cutoff),
            )
        val kept =
            listOf(
                anEnded(account, client, ended = cutoff + TICK),
                anExchanged(account, client, latestExpires = cutoff + TICK),
                aConnection(account, client, created = cutoff + TICK),
                anExchanged(account, client, latestExpires = clock.now() + REFRESH),
                anExchanged(account, client, latestExpires = clock.now() + REFRESH).also {
                    rows.insert(
                        aToken(it, OAuthTokenKind.REFRESH, expires = cutoff, rotated = true),
                    )
                },
            )

        // when
        val count = send(DeleteEndedConnections.Command(account), by = SystemActor)

        // then
        gone.filter { connections.find(account, it) != null }.shouldBeEmpty()
        kept.forEach { connections.find(account, it).shouldNotBeNull() }
        count shouldBe gone.size
    }

    @Test
    fun `deletes their tokens, a rotated refresh token's included`() {
        // given
        val account = accounts.anAccount().id
        val client = agents.aClient()
        val gone = aConnection(account, client, created = cutoff - REFRESH.multipliedBy(3))
        val goneTokens =
            listOf(
                aToken(gone, OAuthTokenKind.REFRESH, expires = cutoff),
                aToken(gone, OAuthTokenKind.REFRESH, expires = cutoff - REFRESH, rotated = true),
                aToken(gone, OAuthTokenKind.ACCESS, expires = cutoff),
            )
        val kept = anExchanged(account, client, latestExpires = cutoff + TICK)
        val keptToken = aToken(kept, OAuthTokenKind.ACCESS, expires = cutoff)
        rows.insert(*(goneTokens + keptToken).toTypedArray())

        // when
        send(DeleteEndedConnections.Command(account), by = SystemActor)

        // then
        rows.tokensLeftOf((goneTokens + keptToken).map { it.id }) shouldContainExactlyInAnyOrder
            listOf(keptToken.id)
    }

    @Test
    fun `erases their change rows, old and new, keeping the command's own log entry`() {
        // given
        val account = accounts.anAccount().id
        val client = agents.aClient()
        val gone = anEnded(account, client, ended = cutoff)
        val kept = anEnded(account, client, ended = cutoff + TICK)
        val commandId = CommandId.new(clock)
        commands.changes(account).map { it.row } shouldContain gone.value

        // when
        send(DeleteEndedConnections.Command(account), by = SystemActor, commandId = commandId)

        // then
        val changed = commands.changes(account).filter { it.table == ConnectionRepository.TABLE }
        changed.map { it.row }.toSet() shouldBe setOf(kept.value)
        commands.logged(account, commandId).shouldNotBeNull().name shouldBe
            "identity:connections:delete-ended"
    }

    @Test
    fun `leaves another account's connections`() {
        // given
        val account = accounts.anAccount().id
        val other = accounts.anAccount().id
        val client = agents.aClient()
        val othersEnded = anEnded(other, client, ended = cutoff - REFRESH)

        // when
        val count = send(DeleteEndedConnections.Command(account), by = SystemActor)

        // then
        connections.find(other, othersEnded).shouldNotBeNull()
        count shouldBe 0
    }

    private fun aConnection(
        account: AccountId,
        client: OAuthClient,
        created: Instant,
        ended: Instant? = null,
    ): ConnectionId {
        val connection =
            Connection.open(
                account,
                people.aPerson().person.id,
                client.id,
                client.redirectUris.first(),
                created,
            )
        ended?.let { connection.end(ConnectionEndReason.DISCONNECTED, it) }
        rows.insert(connection)
        return connection.id
    }

    private fun anEnded(
        account: AccountId,
        client: OAuthClient,
        ended: Instant,
    ) = aConnection(account, client, created = ended - REFRESH, ended = ended)

    private fun anExchanged(
        account: AccountId,
        client: OAuthClient,
        latestExpires: Instant,
    ): ConnectionId {
        val connection =
            aConnection(
                account,
                client,
                created =
                    latestExpires - REFRESH.multipliedBy(3),
            )
        rows.insert(aToken(connection, OAuthTokenKind.REFRESH, expires = latestExpires))
        return connection
    }

    private fun aToken(
        connection: ConnectionId,
        kind: OAuthTokenKind,
        expires: Instant,
        rotated: Boolean = false,
    ): OAuthToken {
        val created = expires - kind.lifetime
        return OAuthToken(
            OAuthTokenId(UuidV7.next(clock)),
            connection,
            kind,
            Token.generate().hash(),
            created,
            expires,
            lastUsedAt = null,
            rotatedAt = created.takeIf { rotated },
            version = 0,
        )
    }

    private companion object {
        val TICK: Duration = Duration.ofNanos(1_000)
        val REFRESH: Duration = OAuthTokenKind.REFRESH.lifetime
    }
}
