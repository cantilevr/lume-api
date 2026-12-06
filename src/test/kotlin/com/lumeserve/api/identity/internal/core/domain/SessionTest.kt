package com.lumeserve.api.identity.internal.core.domain

import com.lumeserve.api.shared.PersonId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.util.UUID

class SessionTest {
    private val now = Instant.parse("2026-12-02T10:00:00Z")

    @Nested
    inner class Open {
        @Test
        fun `starts active, used now, with its user agent`() {
            // when
            val session = aSession("Firefox")

            // then
            session.isActive(now).shouldBeTrue()
            session.createdAt shouldBe now
            session.lastUsedAt shouldBe now
            session.userAgent shouldBe "Firefox"
        }

        @Test
        fun `cuts the user agent to 512 characters`() {
            // when
            val session = aSession("a".repeat(600))

            // then
            session.userAgent shouldBe "a".repeat(512)
        }
    }

    @Nested
    inner class Touch {
        @Test
        fun `records nothing within the hour`() {
            // given
            val session = aSession()

            // when
            val touched = session.touch(now + Duration.ofMinutes(59))

            // then
            touched.shouldBeFalse()
            session.lastUsedAt shouldBe now
        }

        @Test
        fun `records the use once the hour has passed`() {
            // given
            val session = aSession()
            val later = now + Duration.ofHours(1)

            // when
            val touched = session.touch(later)

            // then
            touched.shouldBeTrue()
            session.lastUsedAt shouldBe later
            session.expiresAt shouldBe later + Duration.ofDays(30)
        }
    }

    @Nested
    inner class Activity {
        @Test
        fun `ends after 30 days without use`() {
            // given
            val session = aSession()

            // then
            session.isActive(now + Duration.ofDays(30) - Duration.ofSeconds(1)).shouldBeTrue()
            session.isActive(now + Duration.ofDays(30)).shouldBeFalse()
        }

        @Test
        fun `stays active 30 days from its last recorded use`() {
            // given
            val session = aSession()
            session.touch(now + Duration.ofDays(20))

            // then
            session.isActive(now + Duration.ofDays(45)).shouldBeTrue()
        }

        @Test
        fun `ends when ended`() {
            // given
            val session = aSession()

            // when
            session.end(now)

            // then
            session.isActive(now).shouldBeFalse()
            session.endedAt shouldBe now
        }

        @Test
        fun `can't end twice`() {
            // given
            val session = aSession()
            session.end(now)

            // when
            val refused = shouldThrow<IllegalStateException> { session.end(now) }

            // then
            refused.message shouldBe "${session.id} has already ended"
        }
    }

    @Nested
    inner class EndedSince {
        @Test
        fun `a session left unused ended when it expired`() {
            // given
            val session = aSession()

            // then
            session.endedSince shouldBe now + Duration.ofDays(30)
        }

        @Test
        fun `a session ended while active ended then`() {
            // given
            val session = aSession()
            val ended = now + Duration.ofDays(2)

            // when
            session.end(ended)

            // then
            session.endedSince shouldBe ended
        }

        @Test
        fun `a session ended after it expired ended when it expired`() {
            // given
            val session = aSession()

            // when
            session.end(now + Duration.ofDays(40))

            // then
            session.endedSince shouldBe now + Duration.ofDays(30)
        }
    }

    private fun aSession(userAgent: String = "Safari") =
        Session.open(PersonId(UUID.randomUUID()), Token.generate().hash(), userAgent, now)
}
