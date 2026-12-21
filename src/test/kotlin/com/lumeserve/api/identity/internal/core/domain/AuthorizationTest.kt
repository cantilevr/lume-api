package com.lumeserve.api.identity.internal.core.domain

import com.lumeserve.api.platform.error.Refused
import com.lumeserve.api.platform.security.ConnectionId
import com.lumeserve.api.platform.security.OAuthClientId
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.PersonId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.util.UUID

class AuthorizationTest {
    private val now = Instant.parse("2026-12-19T10:00:00Z")
    private val callback = RedirectUri.of("https://claude.ai/api/mcp/auth_callback")
    private val client =
        OAuthClient.fromDocument(
            ClientIdentifier.parse("https://claude.ai/oauth/claude.json"),
            ClientName.of("Claude"),
            listOf(callback),
            now,
        )
    private val document = ClientDocument(listOf(callback), now)
    private val challenge = CodeChallenge.of("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM")
    private val request =
        AuthorizationRequest(client.clientId, client.name, document, callback, challenge, "xyz")

    @Nested
    inner class Start {
        @Test
        fun `keeps what the agent asked with, unanswered`() {
            // when
            val authorization = Authorization.start(request, now)

            // then
            authorization.request shouldBe request
            authorization.createdAt shouldBe now
            authorization.approval.shouldBeNull()
            authorization.usedAt.shouldBeNull()
            authorization.deniedAt.shouldBeNull()
            authorization.version shouldBe 0
        }

        @Test
        fun `makes its id at its start`() {
            // when
            val authorization = Authorization.start(request, now)

            // then
            authorization.id.value.version() shouldBe 7
            authorization.id.value.mostSignificantBits ushr 16 shouldBe now.toEpochMilli()
        }
    }

    @Nested
    inner class IsPending {
        private val started = Authorization.start(request, now)

        @Test
        fun `is pending for 10 minutes from its start`() {
            // given
            val tenMinutes = now + Duration.ofMinutes(10)

            // when
            val atStart = started.isPending(now)
            val justBefore = started.isPending(tenMinutes - Duration.ofMillis(1))
            val atTen = started.isPending(tenMinutes)

            // then
            started.expiresAt shouldBe tenMinutes
            atStart.shouldBeTrue()
            justBefore.shouldBeTrue()
            atTen.shouldBeFalse()
        }

        @Test
        fun `isn't pending once denied`() {
            // given
            val denied = answered(deniedAt = now)

            // then
            denied.isPending(now).shouldBeFalse()
        }

        @Test
        fun `isn't pending once approved`() {
            // given
            val approved =
                answered(
                    approval =
                        Approval(
                            ConnectionId(UUID.randomUUID()),
                            Token.generate().hash(),
                            now + Duration.ofMinutes(1),
                        ),
                )

            // then
            approved.isPending(now).shouldBeFalse()
        }

        private fun answered(
            approval: Approval? = null,
            deniedAt: Instant? = null,
        ) = Authorization(
            started.id,
            started.request,
            started.createdAt,
            started.expiresAt,
            approval,
            usedAt = null,
            deniedAt = deniedAt,
            version = started.version,
        )
    }

    @Nested
    inner class Approve {
        private val connection = ConnectionId(UUID.randomUUID())
        private val code = Token.generate()

        @Test
        fun `records the connection and the code's hash, valid a minute`() {
            // given
            val authorization = Authorization.start(request, now)

            // when
            authorization.approve(connection, code.hash(), now + Duration.ofMinutes(2))

            // then
            val approval = authorization.approval.shouldNotBeNull()
            approval.connection shouldBe connection
            approval.codeHash.value shouldBe code.hash().value
            approval.codeExpiresAt shouldBe now + Duration.ofMinutes(3)
            authorization.isPending(now + Duration.ofMinutes(2)).shouldBeFalse()
        }

        @Test
        fun `refuses one whose 10 minutes are up as expired`() {
            // given
            val authorization = Authorization.start(request, now)

            // when
            val refused =
                shouldThrow<Refused> {
                    authorization.approve(connection, code.hash(), now + Duration.ofMinutes(10))
                }

            // then
            refused.code.key shouldBe "identity.authorization.expired"
            authorization.approval.shouldBeNull()
        }

        @Test
        fun `refuses one already answered as answered`() {
            // given
            val denied = Authorization.start(request, now).also { it.deny(now) }
            val approved =
                Authorization.start(request, now).also { it.approve(connection, code.hash(), now) }

            // then
            for (answered in listOf(denied, approved)) {
                val refused =
                    shouldThrow<Refused> { answered.approve(connection, code.hash(), now) }
                refused.code.key shouldBe "identity.authorization.answered"
            }
        }
    }

    @Nested
    inner class Deny {
        @Test
        fun `records when a pending one was denied`() {
            // given
            val authorization = Authorization.start(request, now)

            // when
            authorization.deny(now + Duration.ofMinutes(1))

            // then
            authorization.deniedAt shouldBe now + Duration.ofMinutes(1)
            authorization.isPending(now + Duration.ofMinutes(1)).shouldBeFalse()
        }

        @Test
        fun `refuses one whose 10 minutes are up as expired`() {
            // given
            val authorization = Authorization.start(request, now)

            // when
            val refused =
                shouldThrow<Refused> { authorization.deny(now + Duration.ofMinutes(10)) }

            // then
            refused.code.key shouldBe "identity.authorization.expired"
            authorization.deniedAt.shouldBeNull()
        }

        @Test
        fun `refuses one already denied as answered`() {
            // given
            val authorization = Authorization.start(request, now)
            authorization.deny(now)

            // when
            val refused = shouldThrow<Refused> { authorization.deny(now) }

            // then
            refused.code.key shouldBe "identity.authorization.answered"
        }

        @Test
        fun `refuses one approved as answered, even after its 10 minutes`() {
            // given
            val started = Authorization.start(request, now)
            val approved =
                Authorization(
                    started.id,
                    started.request,
                    started.createdAt,
                    started.expiresAt,
                    Approval(
                        ConnectionId(UUID.randomUUID()),
                        Token.generate().hash(),
                        now + Duration.ofMinutes(1),
                    ),
                    usedAt = null,
                    deniedAt = null,
                    version = started.version,
                )

            // when
            val refused =
                shouldThrow<Refused> { approved.deny(now + Duration.ofMinutes(11)) }

            // then
            refused.code.key shouldBe "identity.authorization.answered"
        }
    }

    @Nested
    inner class Redeem {
        private val verifier = CodeVerifier.of("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk")
        private val connection =
            Connection.open(
                AccountId(UUID.randomUUID()),
                PersonId(UUID.randomUUID()),
                OAuthClientId(UUID.randomUUID()),
                callback,
                now,
            )
        private val approved = approvedFor(request)

        @Test
        fun `marks the code used, inside its minute, for its client, redirect URI and verifier`() {
            // given
            val later = now + Duration.ofSeconds(59)

            // when
            approved.redeem(connection, client.clientId, callback.value, verifier, later)

            // then
            approved.usedAt shouldBe later
        }

        @Test
        fun `throws OAuthCodeReused, with the connection and its account, for a code used`() {
            // given
            approved.redeem(connection, client.clientId, callback.value, verifier, now)

            // when
            val reused =
                shouldThrow<OAuthCodeReused> {
                    approved.redeem(connection, client.clientId, callback.value, verifier, now)
                }

            // then
            reused.account shouldBe connection.account
            reused.connection shouldBe connection.id
        }

        @Test
        fun `refuses it once its minute is up`() {
            // given
            val aMinuteLater = now + Duration.ofMinutes(1)

            // then
            approved.refuses(client.clientId, callback.value, verifier, aMinuteLater)
        }

        @Test
        fun `refuses another client`() {
            // given
            val other = ClientIdentifier.parse("https://other.example/client.json")

            // then
            approved.refuses(other, callback.value, verifier)
        }

        @Test
        fun `refuses another redirect URI`() {
            approved.refuses(client.clientId, "$callback/", verifier)
        }

        @Test
        fun `refuses a loopback redirect URI on another port`() {
            // given
            val loopback = RedirectUri.of("http://127.0.0.1:3000/callback")
            val onLoopback =
                approvedFor(
                    AuthorizationRequest(
                        client.clientId,
                        client.name,
                        null,
                        loopback,
                        challenge,
                        null,
                    ),
                )

            // then
            onLoopback.refuses(client.clientId, "http://127.0.0.1:3001/callback", verifier)
        }

        @Test
        fun `refuses a verifier that doesn't meet the challenge`() {
            approved.refuses(client.clientId, callback.value, CodeVerifier.of("a".repeat(43)))
        }

        @Test
        fun `refuses it when its connection has ended`() {
            // given
            connection.end(ConnectionEndReason.DISCONNECTED, now)

            // then
            approved.refuses(client.clientId, callback.value, verifier)
        }

        private fun approvedFor(request: AuthorizationRequest) =
            Authorization.start(request, now).also {
                it.approve(connection.id, Token.generate().hash(), now)
            }

        private fun Authorization.refuses(
            clientId: ClientIdentifier,
            redirectUri: String,
            verifier: CodeVerifier,
            at: Instant = now,
        ) {
            val refused =
                shouldThrow<Refused> { redeem(connection, clientId, redirectUri, verifier, at) }
            refused.code.key shouldBe "identity.oauth_code.invalid"
            usedAt.shouldBeNull()
        }
    }

    @Nested
    inner class DeadSince {
        private val connection = ConnectionId(UUID.randomUUID())
        private val late = now + Authorization.LIFETIME - Duration.ofSeconds(30)

        @Test
        fun `is its expiry when never answered`() {
            Authorization.start(request, now).deadSince shouldBe now + Authorization.LIFETIME
        }

        @Test
        fun `is when it was denied`() {
            // given
            val authorization = Authorization.start(request, now)

            // when
            authorization.deny(late)

            // then
            authorization.deadSince shouldBe late
        }

        @Test
        fun `is its code's expiry when approved and never redeemed, even past its own`() {
            // given
            val authorization = Authorization.start(request, now)

            // when
            authorization.approve(connection, Token.generate().hash(), late)

            // then
            authorization.deadSince shouldBe late + Authorization.CODE_LIFETIME
        }

        @Test
        fun `is when its code was used, even past its own expiry`() {
            // given
            val authorization = Authorization.start(request, now)
            val opened =
                Connection.open(
                    AccountId(UUID.randomUUID()),
                    PersonId(UUID.randomUUID()),
                    OAuthClientId(UUID.randomUUID()),
                    callback,
                    now,
                )
            authorization.approve(opened.id, Token.generate().hash(), late)
            val used = authorization.expiresAt + Duration.ofSeconds(20)
            val verifier = CodeVerifier.of("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk")

            // when
            authorization.redeem(opened, client.clientId, callback.value, verifier, used)

            // then
            authorization.deadSince shouldBe used
        }
    }

    @Nested
    inner class State {
        @Test
        fun `is up to 1,000 printable ASCII characters`() {
            AuthorizationRequest.isState("").shouldBeTrue()
            AuthorizationRequest.isState(" ~aZ09-._").shouldBeTrue()
            AuthorizationRequest.isState("s".repeat(1_000)).shouldBeTrue()
        }

        @Test
        fun `isn't over 1,000 characters, or with a control or non-ASCII character`() {
            AuthorizationRequest.isState("s".repeat(1_001)).shouldBeFalse()
            AuthorizationRequest.isState("a\u0000b").shouldBeFalse()
            AuthorizationRequest.isState("a\nb").shouldBeFalse()
            AuthorizationRequest.isState("a\u007Fb").shouldBeFalse()
            AuthorizationRequest.isState("é").shouldBeFalse()
        }
    }
}
