package com.lumeserve.api.identity.internal.core.application.command

import com.lumeserve.api.identity.internal.core.domain.Approval
import com.lumeserve.api.identity.internal.core.domain.Authorization
import com.lumeserve.api.identity.internal.core.domain.AuthorizationId
import com.lumeserve.api.identity.internal.core.domain.AuthorizationRequest
import com.lumeserve.api.identity.internal.core.domain.ClientIdentifier
import com.lumeserve.api.identity.internal.core.domain.ClientName
import com.lumeserve.api.identity.internal.core.domain.CodeChallenge
import com.lumeserve.api.identity.internal.core.domain.Connection
import com.lumeserve.api.identity.internal.core.domain.ConnectionEndReason
import com.lumeserve.api.identity.internal.core.domain.OAuthClient
import com.lumeserve.api.identity.internal.core.domain.OAuthToken
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenId
import com.lumeserve.api.identity.internal.core.domain.OAuthTokenKind
import com.lumeserve.api.identity.internal.core.domain.RedirectUri
import com.lumeserve.api.identity.internal.core.domain.Token
import com.lumeserve.api.identity.testing.AgentBuilder
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.OAuthTokenRows
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.SweptRows
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.security.ConnectionId
import com.lumeserve.api.platform.security.SystemActor
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.UuidV7
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.context.annotation.Import
import java.time.Duration
import java.time.Instant
import java.util.UUID

@Isolated
@Import(IdentityFixtures::class)
class DeleteDeadOAuthDataTest(
    dispatcher: Dispatcher,
    private val clock: TestClock,
    private val people: PersonBuilder,
    private val agents: AgentBuilder,
    private val tokenRows: OAuthTokenRows,
    private val rows: SweptRows,
) : UseCaseTest(dispatcher, clock) {
    @Test
    fun `deletes authorizations dead for over a day, and nothing else, agreeing with the domain`() {
        // given
        val cutoff = clock.now() - Authorization.KEPT_DEAD
        val lateApproval = Authorization.LIFETIME - Duration.ofSeconds(30)
        val gone =
            listOf(
                anAuthorization(created = cutoff - Authorization.LIFETIME),
                anAuthorization(created = cutoff - LIFETIME_HALF, denied = cutoff),
                anAuthorization(created = cutoff - LIFETIME_HALF, approved = cutoff - CODE),
                anAuthorization(
                    created = cutoff - CODE - lateApproval,
                    approved = cutoff - CODE,
                ),
                anAuthorization(
                    created = cutoff - LIFETIME_HALF,
                    approved = cutoff - CODE + TICK,
                    used = cutoff,
                ),
            )
        val kept =
            listOf(
                anAuthorization(created = cutoff - Authorization.LIFETIME + TICK),
                anAuthorization(created = cutoff - LIFETIME_HALF, denied = cutoff + TICK),
                anAuthorization(
                    created = cutoff - CODE - lateApproval + TICK,
                    approved = cutoff - CODE + TICK,
                ),
                anAuthorization(
                    created = cutoff - Authorization.LIFETIME,
                    approved = cutoff - CODE + TICK,
                    used = cutoff + TICK,
                ),
                anAuthorization(created = clock.now()),
            )
        rows.insert(*(gone + kept).toTypedArray())

        // when
        val count = send(DeleteDeadOAuthData.Command, by = SystemActor)

        // then
        val left = rows.authorizationsLeftOf((gone + kept).map { it.id })
        left shouldContainExactlyInAnyOrder kept.map { it.id }
        (gone + kept).forEach { (it.id in left) shouldBe it.deadSince.isAfter(cutoff) }
        count shouldBeGreaterThanOrEqual gone.size
    }

    @Test
    fun `deletes access and rotated refresh tokens a day past expiry, never a latest one`() {
        // given
        val agent = agents.aConnection(anAccount(), people.aPerson())
        val connection = agent.connection.id
        val cutoff = clock.now() - OAuthToken.KEPT_EXPIRED
        val gone =
            listOf(
                aToken(connection, OAuthTokenKind.ACCESS, expires = cutoff),
                aToken(connection, OAuthTokenKind.REFRESH, expires = cutoff, rotated = true),
            )
        val kept =
            listOf(
                aToken(connection, OAuthTokenKind.ACCESS, expires = cutoff + TICK),
                aToken(connection, OAuthTokenKind.REFRESH, expires = cutoff + TICK, rotated = true),
                aToken(connection, OAuthTokenKind.REFRESH, expires = cutoff - Duration.ofDays(60)),
            )
        rows.insert(*(gone + kept).toTypedArray())

        // when
        val count = send(DeleteDeadOAuthData.Command, by = SystemActor)

        // then
        rows.tokensLeftOf((gone + kept).map { it.id }) shouldContainExactlyInAnyOrder
            kept.map { it.id }
        tokenRows.findByHash(agent.refresh.hash(), OAuthTokenKind.REFRESH).shouldNotBeNull()
        count shouldBeGreaterThanOrEqual gone.size
    }

    @Test
    fun `deletes clients unused for 90 days that no connection or kept authorization names`() {
        // given
        val cutoff = clock.now() - OAuthClient.KEPT_UNUSED
        val gone = listOf(aRegisteredClient(lastUsed = cutoff), aDocumentClient(lastUsed = cutoff))
        val recent = aRegisteredClient(lastUsed = cutoff + TICK)
        val named = aRegisteredClient(lastUsed = cutoff - Duration.ofDays(30))
        val namedByEnded = aDocumentClient(lastUsed = cutoff - Duration.ofDays(30))
        val authorizing = aRegisteredClient(lastUsed = cutoff - Duration.ofDays(30))
        val kept = listOf(recent, named, namedByEnded, authorizing)
        rows.insert(*(gone + kept).toTypedArray())
        aConnectionTo(named)
        aConnectionTo(namedByEnded, ended = true)
        rows.insert(anAuthorization(created = clock.now(), client = authorizing.clientId))

        // when
        val count = send(DeleteDeadOAuthData.Command, by = SystemActor)

        // then
        rows.clientsLeftOf((gone + kept).map { it.id }) shouldContainExactlyInAnyOrder
            kept.map { it.id }
        count shouldBeGreaterThanOrEqual gone.size
    }

    @Test
    fun `leaves no token without its connection, a purged account's included`() {
        // given
        val purged = anAccount()
        val gone = agents.aConnection(purged, people.aPerson())
        val live = agents.aConnection(anAccount(), people.aPerson())
        rows.purge(purged)

        // when
        send(DeleteDeadOAuthData.Command, by = SystemActor)

        // then
        rows.tokensWithoutConnection() shouldBe 0
        tokenRows.findByHash(gone.access.hash(), OAuthTokenKind.ACCESS).shouldBeNull()
        tokenRows.findByHash(gone.refresh.hash(), OAuthTokenKind.REFRESH).shouldBeNull()
        tokenRows.findByHash(live.access.hash(), OAuthTokenKind.ACCESS).shouldNotBeNull()
        tokenRows.findByHash(live.refresh.hash(), OAuthTokenKind.REFRESH).shouldNotBeNull()
    }

    private fun anAuthorization(
        created: Instant,
        approved: Instant? = null,
        used: Instant? = null,
        denied: Instant? = null,
        client: ClientIdentifier = ClientIdentifier.parse("https://agent.example/client.json"),
    ) = Authorization(
        AuthorizationId(UuidV7.next(clock)),
        AuthorizationRequest(
            client,
            ClientName.of("Test agent"),
            null,
            CALLBACK,
            CodeChallenge.of("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"),
            null,
        ),
        created,
        created + Authorization.LIFETIME,
        approved?.let {
            Approval(ConnectionId(UUID.randomUUID()), Token.generate().hash(), it + CODE)
        },
        used,
        denied,
        version = 0,
    )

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

    private fun aRegisteredClient(lastUsed: Instant) =
        OAuthClient.register(ClientName.of("Test agent"), listOf(CALLBACK), lastUsed)

    private fun aDocumentClient(lastUsed: Instant) =
        OAuthClient.fromDocument(
            ClientIdentifier.parse("https://agent.example/${UUID.randomUUID()}.json"),
            ClientName.of("Test agent"),
            listOf(CALLBACK),
            lastUsed,
        )

    private fun aConnectionTo(
        client: OAuthClient,
        ended: Boolean = false,
    ) {
        val connection =
            Connection.open(
                anAccount(),
                people.aPerson().person.id,
                client.id,
                CALLBACK,
                clock.now(),
            )
        if (ended) connection.end(ConnectionEndReason.DISCONNECTED, clock.now())
        rows.insert(connection)
    }

    private fun anAccount() = AccountId(UUID.randomUUID())

    private companion object {
        val TICK: Duration = Duration.ofNanos(1_000)
        val CODE: Duration = Authorization.CODE_LIFETIME
        val LIFETIME_HALF: Duration = Authorization.LIFETIME.dividedBy(2)
        val CALLBACK: RedirectUri = RedirectUri.of("https://agent.example/callback")
    }
}
