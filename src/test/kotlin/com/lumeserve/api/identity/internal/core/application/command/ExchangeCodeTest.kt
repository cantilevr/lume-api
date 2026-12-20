package com.lumeserve.api.identity.internal.core.application.command

import com.lumeserve.api.identity.internal.core.application.service.ConnectionStore
import com.lumeserve.api.identity.internal.core.application.service.IssuedTokens
import com.lumeserve.api.identity.internal.core.domain.CodeVerifier
import com.lumeserve.api.identity.internal.core.domain.ConnectionEndReason
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenKind
import com.lumeserve.api.identity.internal.core.domain.Token
import com.lumeserve.api.identity.testing.AgentBuilder
import com.lumeserve.api.identity.testing.AuthorizationRows
import com.lumeserve.api.identity.testing.ConnectionRows
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.OAuthTokenRows
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.Pkce
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.Refused
import com.lumeserve.api.platform.security.AnonymousActor
import com.lumeserve.api.platform.security.ConnectionId
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.testing.fixtures.InCommand
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.shared.AccountId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.context.annotation.Import
import java.net.URI
import java.time.Duration
import java.util.UUID

@Import(IdentityFixtures::class, CommandRows::class)
class ExchangeCodeTest(
    dispatcher: Dispatcher,
    private val clock: TestClock,
    private val people: PersonBuilder,
    private val agents: AgentBuilder,
    private val authorizations: AuthorizationRows,
    private val connections: ConnectionRows,
    private val tokens: OAuthTokenRows,
    private val connectionStore: ConnectionStore,
    private val command: InCommand,
    private val commands: CommandRows,
) : UseCaseTest(dispatcher, clock) {
    private val account = AccountId(UUID.randomUUID())
    private val owner by lazy { people.anOwner(account) }
    private val client by lazy { agents.aClient() }

    @Test
    fun `issues an access token for an hour and a refresh token for 30 days, for the connection`() {
        // given
        val allowed = allow()

        // when
        val issued = exchange(allowed)

        // then
        issued.expiresIn shouldBe Duration.ofHours(1)
        val access =
            tokens
                .findByHash(
                    issued.access.hash(),
                    OAuthTokenKind.ACCESS,
                ).shouldNotBeNull()
        access.connection shouldBe allowed.connection
        access.expiresAt shouldBe clock.instant() + Duration.ofHours(1)
        val refresh =
            tokens.findByHash(issued.refresh.hash(), OAuthTokenKind.REFRESH).shouldNotBeNull()
        refresh.connection shouldBe allowed.connection
        refresh.expiresAt shouldBe clock.instant() + Duration.ofDays(30)
        authorizations.findByCodeHash(allowed.code.hash()).shouldNotBeNull().usedAt shouldBe
            clock.instant()
    }

    @Test
    fun `takes a resource naming lume's MCP server`() {
        // given
        val allowed = allow()

        // when
        val issued = exchange(allowed, resource = "$ISSUER/mcp")

        // then
        tokens.findByHash(issued.access.hash(), OAuthTokenKind.ACCESS).shouldNotBeNull()
    }

    @Test
    fun `refuses a resource naming another server, leaving the code unused`() {
        // given
        val allowed = allow()

        // when
        val refused =
            shouldThrow<Refused> { exchange(allowed, resource = "https://other.example/mcp") }

        // then
        refused.code.key shouldBe "identity.oauth_request.resource_invalid"
        authorizations
            .findByCodeHash(allowed.code.hash())
            .shouldNotBeNull()
            .usedAt
            .shouldBeNull()
    }

    @Test
    fun `refuses a client_id no client has as unknown`() {
        // given
        val allowed = allow()

        // when
        val unregistered =
            refusal { exchange(allowed, clientId = "lume-client-${UUID.randomUUID()}") }
        val notAnId = refusal { exchange(allowed, clientId = "not a client") }

        // then
        unregistered shouldBe "identity.oauth_client.unknown"
        notAnId shouldBe "identity.oauth_client.unknown"
    }

    @Test
    fun `refuses a code no authorization has`() {
        // given
        val allowed = allow()

        // when
        val refused = refusal { exchange(allowed.copy(code = Token.generate())) }

        // then
        refused shouldBe "identity.oauth_code.invalid"
    }

    @Test
    fun `refuses another known client's code`() {
        // given
        val allowed = allow()
        val other = agents.aClient()

        // when
        val refused = refusal { exchange(allowed, clientId = other.clientId.value) }

        // then
        refused shouldBe "identity.oauth_code.invalid"
    }

    @Test
    fun `refuses another redirect URI`() {
        // given
        val allowed = allow()

        // when
        val refused = refusal { exchange(allowed, redirectUri = "$CALLBACK/other") }

        // then
        refused shouldBe "identity.oauth_code.invalid"
    }

    @Test
    fun `refuses a verifier that doesn't meet the challenge`() {
        // given
        val allowed = allow()

        // when
        val refused = refusal { exchange(allowed.copy(verifier = Pkce.aVerifier())) }

        // then
        refused shouldBe "identity.oauth_code.invalid"
    }

    @Test
    fun `refuses a code whose connection was disconnected meanwhile`() {
        // given
        val allowed = allow()
        end(allowed.connection, ConnectionEndReason.DISCONNECTED)

        // when
        val refused = refusal { exchange(allowed) }

        // then
        refused shouldBe "identity.oauth_code.invalid"
    }

    @Test
    fun `a code exchanged again ends its connection, deletes its tokens and is refused`() {
        // given
        val allowed = allow()
        val first = exchange(allowed)

        // when
        val refused = refusal { exchange(allowed) }

        // then
        refused shouldBe "identity.oauth_code.invalid"
        val connection = connections.find(account, allowed.connection).shouldNotBeNull()
        connection.endedAt shouldBe clock.instant()
        connection.endReason shouldBe ConnectionEndReason.REFRESH_REUSED
        tokens.findByHash(first.access.hash(), OAuthTokenKind.ACCESS).shouldBeNull()
        tokens.findByHash(first.refresh.hash(), OAuthTokenKind.REFRESH).shouldBeNull()
        val logged =
            commands
                .ids(account)
                .mapNotNull { commands.logged(account, CommandId(it)) }
                .single { it.name == "identity:oauth-tokens:issue" }
        logged.actorKind shouldBe "anonymous"
    }

    @Test
    fun `a code exchanged again after its connection ended keeps the reason it ended with`() {
        // given
        val allowed = allow()
        exchange(allowed)
        end(allowed.connection, ConnectionEndReason.DISCONNECTED)

        // when
        val refused = refusal { exchange(allowed) }

        // then
        refused shouldBe "identity.oauth_code.invalid"
        connections.find(account, allowed.connection).shouldNotBeNull().endReason shouldBe
            ConnectionEndReason.DISCONNECTED
    }

    @Nested
    @Isolated
    inner class `As time passes` {
        @Test
        fun `refuses a code whose minute is up`() {
            // given
            val allowed = allow()
            clock.advance(Duration.ofMinutes(1))

            // when
            val refused = refusal { exchange(allowed) }

            // then
            refused shouldBe "identity.oauth_code.invalid"
        }
    }

    private fun allow(): Allowed {
        val pending = agents.aPendingAuthorization(client)
        val allowed =
            send(
                AllowAuthorization.Command(account, pending.authorization.id, owner.person.id),
                by = owner.actor,
            )
        val code =
            URI(allowed.redirectTo)
                .rawQuery
                .split("&")
                .first { it.startsWith("code=") }
                .removePrefix("code=")
        return Allowed(allowed.connection, Token(code), pending.verifier)
    }

    private fun exchange(
        allowed: Allowed,
        clientId: String = client.clientId.value,
        redirectUri: String = CALLBACK,
        resource: String? = null,
    ): IssuedTokens =
        send(
            ExchangeCode.Command(allowed.code, clientId, redirectUri, allowed.verifier, resource),
            by = AnonymousActor,
        )

    private fun refusal(exchange: () -> IssuedTokens): String =
        shouldThrow<Refused> { exchange() }.code.key

    private fun end(
        connection: ConnectionId,
        reason: ConnectionEndReason,
    ) = command.inAccount(account) { connectionStore.end(account, connection, reason) }

    private data class Allowed(
        val connection: ConnectionId,
        val code: Token,
        val verifier: CodeVerifier,
    )

    private companion object {
        const val ISSUER = "https://api.lumeserve.test"
        const val CALLBACK = "https://agent.example/callback"
    }
}
