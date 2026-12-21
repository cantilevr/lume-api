package com.lumeserve.api.platform.limits

import com.lumeserve.api.platform.testing.fixtures.TestClock
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import java.time.Duration
import java.time.Instant

@Isolated
class RateLimitsTest {
    private val clock = TestClock(Instant.parse("2026-12-18T10:00:00Z"))
    private val limits =
        RateLimits(
            LimitSettings(
                peoplePerMinute = 3,
                anonymousPerMinute = 2,
                clientRegistrationsPerHour = 2,
                agentRefreshesPerHour = 2,
            ),
            clock,
        )

    @Test
    fun `a caller over its rule's limit in a minute is refused until the next fits`() {
        // given
        repeat(3) { limits.take(LimitRule.PEOPLE, PERSON).shouldBeNull() }

        // when
        val wait = limits.take(LimitRule.PEOPLE, PERSON)

        // then
        wait shouldBe Duration.ofSeconds(80)
    }

    @Test
    fun `each rule has its own limit`() {
        // given
        repeat(2) { limits.take(LimitRule.ANONYMOUS, ADDRESS).shouldBeNull() }

        // when
        val wait = limits.take(LimitRule.ANONYMOUS, ADDRESS)

        // then
        wait shouldBe Duration.ofSeconds(90)
    }

    @Test
    fun `client registrations count over an hour`() {
        // given
        repeat(2) { limits.take(LimitRule.CLIENT_REGISTRATIONS, ADDRESS).shouldBeNull() }

        // when
        val wait = limits.take(LimitRule.CLIENT_REGISTRATIONS, ADDRESS)

        // then
        wait shouldBe Duration.ofMinutes(90)
    }

    @Test
    fun `agent refreshes count over an hour`() {
        // given
        repeat(2) { limits.take(LimitRule.AGENT_REFRESHES, CONNECTION).shouldBeNull() }

        // when
        val wait = limits.take(LimitRule.AGENT_REFRESHES, CONNECTION)

        // then
        wait shouldBe Duration.ofMinutes(90)
    }

    @Test
    fun `each key and each rule counts apart`() {
        // given
        repeat(3) { limits.take(LimitRule.PEOPLE, PERSON) }

        // then
        limits.take(LimitRule.PEOPLE, "someone else").shouldBeNull()
        limits.take(LimitRule.ANONYMOUS, PERSON).shouldBeNull()
    }

    @Test
    fun `a refused call isn't counted`() {
        // given
        repeat(3) { limits.take(LimitRule.PEOPLE, PERSON) }
        repeat(5) { limits.take(LimitRule.PEOPLE, PERSON) }

        // when
        clock.advance(Duration.ofSeconds(80))

        // then
        limits.take(LimitRule.PEOPLE, PERSON).shouldBeNull()
    }

    @Test
    fun `the previous minute counts by how much of it is still within the last minute`() {
        // given
        repeat(3) { limits.take(LimitRule.PEOPLE, PERSON) }
        clock.advance(Duration.ofSeconds(90))

        // when
        val first = limits.take(LimitRule.PEOPLE, PERSON)
        val second = limits.take(LimitRule.PEOPLE, PERSON)

        // then
        first.shouldBeNull()
        second shouldBe Duration.ofSeconds(10)
    }

    @Test
    fun `the wait is at least a second`() {
        // given
        repeat(3) { limits.take(LimitRule.PEOPLE, PERSON) }
        clock.advance(Duration.ofSeconds(90))
        limits.take(LimitRule.PEOPLE, PERSON).shouldBeNull()
        clock.advance(Duration.ofMillis(9_900))

        // when
        val wait = limits.take(LimitRule.PEOPLE, PERSON)

        // then
        wait shouldBe Duration.ofSeconds(1)
    }

    @Test
    fun `a caller not seen for two minutes is forgotten, one seen in the last is kept`() {
        // given
        limits.take(LimitRule.PEOPLE, PERSON)
        clock.advance(Duration.ofMinutes(1))
        limits.take(LimitRule.ANONYMOUS, ADDRESS)

        // when
        clock.advance(Duration.ofMinutes(1))
        val forgotten = limits.sweep()

        // then
        forgotten shouldBe 1
        limits.sweep() shouldBe 0
    }

    private companion object {
        const val PERSON = "person:1"
        const val ADDRESS = "192.0.2.1"
        const val CONNECTION = "connection:1"
    }
}
