package com.lumeserve.api.shared

import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldStartWith
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class IdsTest {
    private val clock = Clock.fixed(Instant.parse("2026-11-27T10:00:00Z"), ZoneOffset.UTC)

    @Test
    fun `a new id is a UUIDv7 holding the clock's time`() {
        val id = AccountId.new(clock).value

        id.version() shouldBe 7
        id.variant() shouldBe 2
        id.mostSignificantBits ushr 16 shouldBe clock.millis()
    }

    @Test
    fun `ids made in the same millisecond differ`() {
        val ids = List(1000) { PersonId.new(clock) }

        ids.toSet().size shouldBe 1000
    }

    @Test
    fun `an id prints its kind and its UUID`() {
        val id = AccountId.new(clock)

        id.toString() shouldBe "account:${id.value}"
        PersonId.new(clock).toString() shouldStartWith "person:"
        ListingId.new(clock).toString() shouldStartWith "listing:"
        OfferId.new(clock).toString() shouldStartWith "offer:"
    }
}
