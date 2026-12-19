package com.lumeserve.api.identity.internal.core.domain

import com.lumeserve.api.platform.security.OAuthClientId
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.PersonId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.util.UUID

class ConnectionTest {
    private val now = Instant.parse("2026-12-19T10:00:00Z")
    private val account = AccountId(UUID.randomUUID())
    private val person = PersonId(UUID.randomUUID())
    private val client = OAuthClientId(UUID.randomUUID())
    private val callback = RedirectUri.of("https://claude.ai/api/mcp/auth_callback")

    @Nested
    inner class Open {
        @Test
        fun `connects the person's agent in the account, through the client and its redirect`() {
            // when
            val connection = Connection.open(account, person, client, callback, now)

            // then
            connection.account shouldBe account
            connection.person shouldBe person
            connection.client shouldBe client
            connection.redirectUri shouldBe callback
            connection.createdAt shouldBe now
            connection.endedAt.shouldBeNull()
            connection.endReason.shouldBeNull()
            connection.isEnded.shouldBeFalse()
            connection.version shouldBe 0
        }

        @Test
        fun `makes its id at its opening`() {
            // when
            val connection = Connection.open(account, person, client, callback, now)

            // then
            connection.id.value.version() shouldBe 7
            connection.id.value.mostSignificantBits ushr 16 shouldBe now.toEpochMilli()
        }
    }

    @Nested
    inner class End {
        private val later = now + Duration.ofHours(1)

        @Test
        fun `ends it with its reason`() {
            // given
            val connection = Connection.open(account, person, client, callback, now)

            // when
            connection.end(ConnectionEndReason.REVOKED, later)

            // then
            connection.isEnded.shouldBeTrue()
            connection.endedAt shouldBe later
            connection.endReason shouldBe ConnectionEndReason.REVOKED
        }

        @Test
        fun `refuses to end it again, keeping its first end`() {
            // given
            val connection = Connection.open(account, person, client, callback, now)
            connection.end(ConnectionEndReason.DISCONNECTED, later)

            // when
            shouldThrow<IllegalStateException> {
                connection.end(ConnectionEndReason.REFRESH_REUSED, later + Duration.ofMinutes(1))
            }

            // then
            connection.endedAt shouldBe later
            connection.endReason shouldBe ConnectionEndReason.DISCONNECTED
        }
    }
}
