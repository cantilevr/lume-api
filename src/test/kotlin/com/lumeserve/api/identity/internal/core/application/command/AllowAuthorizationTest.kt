package com.lumeserve.api.identity.internal.core.application.command

import com.lumeserve.api.identity.internal.core.domain.Authorization
import com.lumeserve.api.identity.internal.core.domain.AuthorizationId
import com.lumeserve.api.identity.internal.core.domain.ClientIdentifier
import com.lumeserve.api.identity.internal.core.domain.ClientName
import com.lumeserve.api.identity.internal.core.domain.OAuthClient
import com.lumeserve.api.identity.internal.core.domain.OAuthClientKind
import com.lumeserve.api.identity.internal.core.domain.RedirectUri
import com.lumeserve.api.identity.internal.core.domain.Token
import com.lumeserve.api.identity.testing.AgentBuilder
import com.lumeserve.api.identity.testing.AuthorizationRows
import com.lumeserve.api.identity.testing.ClientRows
import com.lumeserve.api.identity.testing.ConnectionRows
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.TestPerson
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.NotAllowed
import com.lumeserve.api.platform.error.NotFound
import com.lumeserve.api.platform.error.Refused
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.shared.AccountId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.context.annotation.Import
import java.net.URI
import java.net.URLEncoder
import java.time.Duration
import java.util.UUID
import kotlin.text.Charsets.UTF_8

@Import(IdentityFixtures::class)
class AllowAuthorizationTest(
    dispatcher: Dispatcher,
    private val clock: TestClock,
    private val people: PersonBuilder,
    private val agents: AgentBuilder,
    private val authorizations: AuthorizationRows,
    private val clients: ClientRows,
    private val connections: ConnectionRows,
) : UseCaseTest(dispatcher, clock) {
    private val account = AccountId(UUID.randomUUID())
    private val owner by lazy { people.anOwner(account) }

    @Test
    fun `opens a connection for the person, the client and the account, with the redirect URI`() {
        // given
        val client = agents.aClient()
        val authorization = agents.aPendingAuthorization(client).authorization

        // when
        val allowed = allow(authorization.id)

        // then
        val connection = connections.find(account, allowed.connection).shouldNotBeNull()
        connection.person shouldBe owner.person.id
        connection.client shouldBe client.id
        connection.redirectUri shouldBe authorization.request.redirectUri
        connection.createdAt shouldBe clock.instant()
        connection.endedAt.shouldBeNull()
    }

    @Test
    fun `answers the redirect URI with a code, its state and iss`() {
        // given
        val authorization =
            agents.aPendingAuthorization(agents.aClient(), state = "agent state").authorization

        // when
        val redirectTo = allow(authorization.id).redirectTo

        // then
        val code = codeIn(redirectTo)
        redirectTo shouldBe "$CALLBACK?code=$code&state=agent+state&iss=${encode(ISSUER)}"
    }

    @Test
    fun `sends no state when the agent sent none, and keeps the redirect URI's own query`() {
        // given
        val withQuery = RedirectUri.of("$CALLBACK?session=1")
        val client = agents.aClient(redirectUris = listOf(withQuery))
        val authorization = agents.aPendingAuthorization(client).authorization

        // when
        val redirectTo = allow(authorization.id).redirectTo

        // then
        redirectTo shouldBe
            "$CALLBACK?session=1&code=${codeIn(redirectTo)}&iss=${encode(ISSUER)}"
    }

    @Test
    fun `approves the authorization with the code's hash, valid a minute, and the connection`() {
        // given
        val authorization = agents.aPendingAuthorization(agents.aClient()).authorization

        // when
        val allowed = allow(authorization.id)

        // then
        val code = Token(codeIn(allowed.redirectTo))
        val approved = authorizations.findByCodeHash(code.hash()).shouldNotBeNull()
        approved.id shouldBe authorization.id
        val approval = approved.approval.shouldNotBeNull()
        approval.connection shouldBe allowed.connection
        approval.codeExpiresAt shouldBe clock.instant() + Duration.ofMinutes(1)
    }

    @Test
    fun `saves a document's client the authorization carries, as it was fetched`() {
        // given
        val authorization = aPendingWithDocument()
        val request = authorization.request
        clients.findByClientId(request.clientId).shouldBeNull()

        // when
        val allowed = allow(authorization.id)

        // then
        val saved = clients.findByClientId(request.clientId).shouldNotBeNull()
        saved.kind shouldBe OAuthClientKind.METADATA_DOCUMENT
        saved.name shouldBe request.clientName
        saved.redirectUris shouldBe request.document?.redirectUris
        saved.fetchedAt shouldBe request.document?.fetchedAt
        saved.lastUsedAt shouldBe clock.instant()
        connections.find(account, allowed.connection).shouldNotBeNull().client shouldBe saved.id
    }

    @Test
    fun `refreshes a document's client saved from an older copy, keeping its id`() {
        // given
        val kept =
            clients.upsertDocument(
                OAuthClient.fromDocument(
                    ClientIdentifier.parse("https://agent.example/${UUID.randomUUID()}.json"),
                    ClientName.of("Document agent"),
                    listOf(RedirectUri.of(CALLBACK)),
                    clock.instant() - Duration.ofHours(2),
                ),
            )
        val authorization = aPendingWithDocument(kept.clientId, ClientName.of("Renamed"))

        // when
        val allowed = allow(authorization.id)

        // then
        val saved = clients.find(kept.id).shouldNotBeNull()
        saved.name shouldBe ClientName.of("Renamed")
        saved.fetchedAt shouldBe authorization.request.document?.fetchedAt
        connections.find(account, allowed.connection).shouldNotBeNull().client shouldBe kept.id
    }

    @Test
    fun `keeps a document's client saved from a newer copy`() {
        // given
        val kept = agents.aClient(OAuthClientKind.METADATA_DOCUMENT)
        val authorization = aPendingWithDocument(kept.clientId, ClientName.of("Older name"))

        // when
        val allowed = allow(authorization.id)

        // then
        val saved = clients.find(kept.id).shouldNotBeNull()
        saved.name shouldBe kept.name
        saved.fetchedAt shouldBe kept.fetchedAt
        saved.lastUsedAt shouldBe clock.instant()
        connections.find(account, allowed.connection).shouldNotBeNull().client shouldBe kept.id
    }

    @Test
    fun `opens a connection of its own for each allowed request`() {
        // given
        val client = agents.aClient()
        val first = agents.aPendingAuthorization(client).authorization
        val second = agents.aPendingAuthorization(client).authorization

        // when
        val one = allow(first.id).connection
        val other = allow(second.id).connection

        // then
        one shouldNotBe other
        connections
            .find(account, one)
            .shouldNotBeNull()
            .endedAt
            .shouldBeNull()
    }

    @Test
    fun `answers the same address, with the same code, when sent again with the same key`() {
        // given
        val authorization = agents.aPendingAuthorization(agents.aClient()).authorization
        val key = CommandId.new(clock)
        val first = allow(authorization.id, commandId = key)

        // when
        val again = allow(authorization.id, commandId = key)

        // then
        again shouldBe first
    }

    @Test
    fun `refuses an unknown authorization as not found`() {
        // when
        val refused = shouldThrow<NotFound> { allow(AuthorizationId(UUID.randomUUID())) }

        // then
        refused.code.key shouldBe "identity.authorization.not_found"
    }

    @Test
    fun `refuses one already answered as answered`() {
        // given
        val authorization = agents.aPendingAuthorization(agents.aClient()).authorization
        allow(authorization.id)

        // when
        val refused = shouldThrow<Refused> { allow(authorization.id) }

        // then
        refused.code.key shouldBe "identity.authorization.answered"
    }

    @Test
    fun `refuses someone who isn't an owner of the account, opening nothing`() {
        // given
        val stranger = people.aPerson()
        val authorization = agents.aPendingAuthorization(agents.aClient()).authorization

        // when
        shouldThrow<NotAllowed> { allow(authorization.id, by = stranger) }

        // then
        authorizations
            .find(authorization.id)
            .shouldNotBeNull()
            .approval
            .shouldBeNull()
    }

    @Test
    fun `refuses an owner of another account`() {
        // given
        val elsewhere = people.anOwner(AccountId(UUID.randomUUID()))
        val authorization = agents.aPendingAuthorization(agents.aClient()).authorization

        // when / then
        shouldThrow<NotAllowed> { allow(authorization.id, by = elsewhere) }
    }

    @Nested
    @Isolated
    inner class `As time passes` {
        @Test
        fun `marks a registered client used`() {
            // given
            val client = agents.aClient()
            val authorization = agents.aPendingAuthorization(client).authorization
            clock.advance(Duration.ofSeconds(30))

            // when
            allow(authorization.id)

            // then
            clients.find(client.id).shouldNotBeNull().lastUsedAt shouldBe clock.instant()
        }

        @Test
        fun `refuses one whose 10 minutes are up as expired, leaving it unapproved`() {
            // given
            val authorization = aPendingWithDocument()
            clock.advance(Duration.ofMinutes(10))

            // when
            val refused = shouldThrow<Refused> { allow(authorization.id) }

            // then
            refused.code.key shouldBe "identity.authorization.expired"
            authorizations
                .find(authorization.id)
                .shouldNotBeNull()
                .approval
                .shouldBeNull()
            clients.findByClientId(authorization.request.clientId).shouldBeNull()
        }
    }

    private fun aPendingWithDocument(
        clientId: ClientIdentifier =
            ClientIdentifier.parse("https://agent.example/${UUID.randomUUID()}.json"),
        name: ClientName = ClientName.of("Document agent"),
    ): Authorization {
        val fetched =
            OAuthClient.fromDocument(
                clientId,
                name,
                listOf(RedirectUri.of(CALLBACK)),
                clock.instant() - Duration.ofHours(1),
            )
        return agents.aPendingAuthorization(fetched, fetched = true).authorization
    }

    private fun allow(
        id: AuthorizationId,
        by: TestPerson = owner,
        commandId: CommandId = CommandId.new(clock),
    ) = send(
        AllowAuthorization.Command(account, id, by.person.id),
        by = by.actor,
        commandId = commandId,
    )

    private fun codeIn(redirectTo: String): String =
        URI(redirectTo)
            .rawQuery
            .split("&")
            .first { it.startsWith("code=") }
            .removePrefix("code=")

    private fun encode(text: String) = URLEncoder.encode(text, UTF_8)

    private companion object {
        const val ISSUER = "https://api.lumeserve.test"
        const val CALLBACK = "https://agent.example/callback"
    }
}
