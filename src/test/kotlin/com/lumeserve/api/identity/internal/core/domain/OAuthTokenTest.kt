package com.lumeserve.api.identity.internal.core.domain

import com.lumeserve.api.platform.security.ConnectionId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.util.UUID

class OAuthTokenTest {
    private val now = Instant.parse("2026-12-19T10:00:00Z")
    private val connection = ConnectionId(UUID.randomUUID())

    @Nested
    inner class Pair {
        @Test
        fun `makes an access token for an hour and a refresh token for 30 days`() {
            // when
            val pair = OAuthToken.pair(connection, now)

            // then
            pair.access.kind shouldBe OAuthTokenKind.ACCESS
            pair.access.expiresAt shouldBe now + Duration.ofHours(1)
            pair.refresh.kind shouldBe OAuthTokenKind.REFRESH
            pair.refresh.expiresAt shouldBe now + Duration.ofDays(30)
        }

        @Test
        fun `makes both for the connection, new, at that moment`() {
            // when
            val pair = OAuthToken.pair(connection, now)

            // then
            for (token in listOf(pair.access, pair.refresh)) {
                token.connection shouldBe connection
                token.createdAt shouldBe now
                token.lastUsedAt.shouldBeNull()
                token.rotatedAt.shouldBeNull()
                token.version shouldBe 0
                token.id.value.version() shouldBe 7
                token.id.value.mostSignificantBits ushr 16 shouldBe now.toEpochMilli()
            }
            pair.refresh.id shouldNotBe pair.access.id
        }

        @Test
        fun `keeps only each value's hash, beside the value of its own kind`() {
            // when
            val pair = OAuthToken.pair(connection, now)

            // then
            pair.accessValue.kind shouldBe OAuthTokenKind.ACCESS
            pair.refreshValue.kind shouldBe OAuthTokenKind.REFRESH
            pair.access.tokenHash.value
                .toList() shouldContainExactly
                pair.accessValue
                    .hash()
                    .value
                    .toList()
            pair.refresh.tokenHash.value
                .toList() shouldContainExactly
                pair.refreshValue
                    .hash()
                    .value
                    .toList()
            pair.refreshValue.token shouldNotBe pair.accessValue.token
        }
    }

    @Nested
    inner class IsLive {
        @Test
        fun `is live until it expires`() {
            // given
            val access = OAuthToken.pair(connection, now).access

            // then
            access.isLive(now + Duration.ofHours(1) - Duration.ofMillis(1)).shouldBeTrue()
            access.isLive(now + Duration.ofHours(1)).shouldBeFalse()
        }

        @Test
        fun `a refresh token isn't live once rotated`() {
            // given
            val refresh = OAuthToken.pair(connection, now).refresh

            // when
            refresh.rotate(now)

            // then
            refresh.isLive(now).shouldBeFalse()
        }
    }

    @Nested
    inner class Rotate {
        @Test
        fun `rotates a live refresh token at that moment`() {
            // given
            val refresh = OAuthToken.pair(connection, now).refresh
            val later = now + Duration.ofDays(1)

            // when
            refresh.rotate(later)

            // then
            refresh.rotatedAt shouldBe later
        }

        @Test
        fun `refuses an access token`() {
            // given
            val access = OAuthToken.pair(connection, now).access

            // then
            shouldThrow<IllegalStateException> { access.rotate(now) }
            access.rotatedAt.shouldBeNull()
        }

        @Test
        fun `refuses a rotated refresh token, keeping its first rotation`() {
            // given
            val refresh = OAuthToken.pair(connection, now).refresh
            refresh.rotate(now)

            // then
            shouldThrow<IllegalStateException> { refresh.rotate(now + Duration.ofSeconds(1)) }
            refresh.rotatedAt shouldBe now
        }

        @Test
        fun `refuses an expired refresh token`() {
            // given
            val refresh = OAuthToken.pair(connection, now).refresh

            // then
            shouldThrow<IllegalStateException> { refresh.rotate(now + Duration.ofDays(30)) }
            refresh.rotatedAt.shouldBeNull()
        }
    }

    @Nested
    inner class ReuseGrace {
        @Test
        fun `a rotated refresh token is in its grace for 10 seconds from its rotation`() {
            // given
            val refresh = OAuthToken.pair(connection, now).refresh
            refresh.rotate(now)

            // then
            refresh.isInReuseGrace(now).shouldBeTrue()
            refresh
                .isInReuseGrace(
                    now + Duration.ofSeconds(10) - Duration.ofMillis(1),
                ).shouldBeTrue()
            refresh.isInReuseGrace(now + Duration.ofSeconds(10)).shouldBeFalse()
        }

        @Test
        fun `a refresh token not rotated isn't in a grace`() {
            // given
            val refresh = OAuthToken.pair(connection, now).refresh

            // then
            refresh.isInReuseGrace(now).shouldBeFalse()
        }
    }

    @Nested
    inner class Touch {
        @Test
        fun `records the first use at once`() {
            // given
            val access = OAuthToken.pair(connection, now).access
            val used = now + Duration.ofMinutes(1)

            // when
            val touched = access.touch(used)

            // then
            touched.shouldBeTrue()
            access.lastUsedAt shouldBe used
        }

        @Test
        fun `records a use again only an hour after the last`() {
            // given
            val access = OAuthToken.pair(connection, now).access
            access.touch(now)

            // when
            val within = access.touch(now + Duration.ofMinutes(59))
            val after = access.touch(now + Duration.ofHours(1))

            // then
            within.shouldBeFalse()
            after.shouldBeTrue()
            access.lastUsedAt shouldBe now + Duration.ofHours(1)
        }

        @Test
        fun `is due when touch would record, without recording`() {
            // given
            val access = OAuthToken.pair(connection, now).access

            // when
            val due = access.isTouchDue(now)

            // then
            due.shouldBeTrue()
            access.lastUsedAt.shouldBeNull()
            access.touch(now)
            access.isTouchDue(now + Duration.ofMinutes(59)).shouldBeFalse()
        }
    }

    @Nested
    inner class LastUse {
        @Test
        fun `is its creation until it's used or rotated`() {
            // given
            val tokens = OAuthToken.pair(connection, now)

            // then
            tokens.access.lastUse shouldBe now
            tokens.refresh.lastUse shouldBe now
        }

        @Test
        fun `is an access token's last recorded use`() {
            // given
            val access = OAuthToken.pair(connection, now).access
            val used = now + Duration.ofMinutes(5)

            // when
            access.touch(used)

            // then
            access.lastUse shouldBe used
        }

        @Test
        fun `is a refresh token's rotation`() {
            // given
            val refresh = OAuthToken.pair(connection, now).refresh
            val rotated = now + Duration.ofDays(2)

            // when
            refresh.rotate(rotated)

            // then
            refresh.lastUse shouldBe rotated
        }
    }
}
