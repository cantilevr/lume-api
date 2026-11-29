package com.lumeserve.api.platform.testing.fixtures

import org.springframework.boot.test.context.TestComponent
import org.springframework.context.annotation.Primary
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

@TestComponent
@Primary
class TestClock(
    @Volatile private var now: Instant = Clock.systemUTC().instant(),
) : Clock() {
    override fun instant(): Instant = now

    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId): Clock = Clock.fixed(now, zone)

    fun now(): Instant = now

    fun advance(by: Duration) {
        now += by
    }

    fun set(to: Instant) {
        now = to
    }
}
