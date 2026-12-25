package com.lumeserve.api.identity.internal.adapter.persistence

import com.lumeserve.api.identity.internal.core.domain.Approval
import com.lumeserve.api.identity.internal.core.domain.Authorization
import com.lumeserve.api.identity.internal.core.domain.AuthorizationId
import com.lumeserve.api.identity.internal.core.domain.AuthorizationRequest
import com.lumeserve.api.identity.internal.core.domain.ClientDocument
import com.lumeserve.api.identity.internal.core.domain.CodeChallenge
import com.lumeserve.api.identity.internal.core.domain.OAuthClientKind
import com.lumeserve.api.identity.internal.core.domain.Token
import com.lumeserve.api.identity.internal.core.domain.TokenHash
import com.lumeserve.api.identity.testing.AgentBuilder
import com.lumeserve.api.identity.testing.AuthorizationRows
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.platform.security.ConnectionId
import com.lumeserve.api.platform.testing.IntegrationTest
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.UUID

@IntegrationTest
@SpringBootTest
@Import(TestDatabase::class, TestClock::class, IdentityFixtures::class)
class AuthorizationRepositoryTest(
    private val agents: AgentBuilder,
    private val rows: AuthorizationRows,
    private val clock: Clock,
) {
    private val challenge = CodeChallenge.of("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM")

    @Nested
    inner class ById {
        @Test
        fun `saves an authorization outside any account, with its document, read back by id`() {
            // given
            val client = agents.aClient(kind = OAuthClientKind.METADATA_DOCUMENT)
            val document = ClientDocument(client.redirectUris, clock.instant())
            val request =
                AuthorizationRequest(
                    client.clientId,
                    client.name,
                    document,
                    client.redirectUris.first(),
                    challenge,
                    "xyz",
                )
            val authorization = Authorization.start(request, clock.instant())

            // when
            rows.insert(authorization)

            // then
            for (read in listOf(rows.find(authorization.id), rows.lock(authorization.id))) {
                read.shouldNotBeNull() shouldMatch authorization
            }
        }

        @Test
        fun `saves an authorization with no document and no state`() {
            // given
            val authorization = aPending()

            // when
            rows.insert(authorization)

            // then
            val read = rows.find(authorization.id).shouldNotBeNull()
            read.request.document.shouldBeNull()
            read.request.state.shouldBeNull()
        }

        @Test
        fun `reads none for an unknown id`() {
            // given
            val unknown = AuthorizationId(UUID.randomUUID())

            // then
            rows.find(unknown).shouldBeNull()
            rows.lock(unknown).shouldBeNull()
        }
    }

    @Nested
    inner class ByCodeHash {
        @Test
        fun `reads an approved authorization by its code's hash`() {
            // given
            val code = Token.generate()
            val approved = approved(aPending().also(rows::insert), code.hash())
            rows.update(approved).shouldBeTrue()

            // then
            for (read in listOf(
                rows.findByCodeHash(code.hash()),
                rows.lockByCodeHash(code.hash()),
            )) {
                read.shouldNotBeNull().id shouldBe approved.id
            }
        }

        @Test
        fun `reads none for a hash no authorization has`() {
            // given
            rows.insert(aPending())
            val unknown = Token.generate().hash()

            // then
            rows.findByCodeHash(unknown).shouldBeNull()
            rows.lockByCodeHash(unknown).shouldBeNull()
        }
    }

    @Nested
    inner class Update {
        @Test
        fun `saves its answer and its code's use at its version, raising it`() {
            // given
            val pending = aPending().also(rows::insert)
            val hash = Token.generate().hash()
            val later = clock.instant() + Duration.ofMinutes(2)
            val used = approved(pending, hash, usedAt = later)

            // when
            val saved = rows.update(used)

            // then
            saved.shouldBeTrue()
            val read = rows.find(pending.id).shouldNotBeNull()
            val approval = read.approval.shouldNotBeNull()
            approval.connection shouldBe used.approval?.connection
            approval.codeHash.value shouldBe hash.value
            approval.codeExpiresAt shouldBe used.approval?.codeExpiresAt
            read.usedAt shouldBe later
            read.deniedAt.shouldBeNull()
            read.version shouldBe 1
        }

        @Test
        fun `saves a denial`() {
            // given
            val pending = aPending().also(rows::insert)
            val denied = copy(pending, deniedAt = clock.instant())

            // when
            rows.update(denied).shouldBeTrue()

            // then
            rows.find(pending.id).shouldNotBeNull().deniedAt shouldBe denied.deniedAt
        }

        @Test
        fun `refuses an authorization changed since it was read`() {
            // given
            val pending = aPending().also(rows::insert)
            rows.update(pending)

            // when
            val saved = rows.update(pending)

            // then
            saved.shouldBeFalse()
        }
    }

    private fun aPending(): Authorization {
        val client = agents.aClient()
        val request =
            AuthorizationRequest(
                client.clientId,
                client.name,
                null,
                client.redirectUris.first(),
                challenge,
                null,
            )
        return Authorization.start(request, clock.instant())
    }

    private fun approved(
        authorization: Authorization,
        hash: TokenHash,
        usedAt: Instant? = null,
    ) = copy(
        authorization,
        approval =
            Approval(
                ConnectionId(UUID.randomUUID()),
                hash,
                clock.instant() + Duration.ofMinutes(1),
            ),
        usedAt = usedAt,
    )

    private fun copy(
        authorization: Authorization,
        approval: Approval? = null,
        usedAt: Instant? = null,
        deniedAt: Instant? = null,
    ) = Authorization(
        authorization.id,
        authorization.request,
        authorization.createdAt,
        authorization.expiresAt,
        approval,
        usedAt,
        deniedAt,
        authorization.version,
    )

    private infix fun Authorization.shouldMatch(expected: Authorization) {
        id shouldBe expected.id
        request shouldBe expected.request
        createdAt shouldBe expected.createdAt
        expiresAt shouldBe expected.expiresAt
        approval.shouldBeNull()
        usedAt.shouldBeNull()
        deniedAt.shouldBeNull()
        version shouldBe 0
    }
}
