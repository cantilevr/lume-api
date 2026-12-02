package com.lumeserve.api.platform.testing.fixtures

import org.springframework.boot.test.context.TestComponent
import org.springframework.context.annotation.Primary
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

@TestComponent
@Primary
class TestClock(
    @Volatile private var now: Instant = Clock.systemUTC().instant().truncatedTo(ChronoUnit.MICROS),
) : Clock() {
    override fun instant(): Instant = now

    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId): Clock = InZone(this, zone)

    fun now(): Instant = now

    fun advance(by: Duration) {
        now += by
    }

    fun set(to: Instant) {
        now = to.truncatedTo(ChronoUnit.MICROS)
    }

    private class InZone(
        private val clock: TestClock,
        private val zone: ZoneId,
    ) : Clock() {
        override fun instant(): Instant = clock.instant()

        override fun getZone(): ZoneId = zone

        override fun withZone(zone: ZoneId): Clock = InZone(clock, zone)
    }
}
