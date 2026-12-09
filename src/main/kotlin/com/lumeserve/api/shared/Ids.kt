package com.lumeserve.api.shared

import com.fasterxml.uuid.Generators
import com.fasterxml.uuid.UUIDClock
import java.security.SecureRandom
import java.time.Clock
import java.util.UUID

@JvmInline
value class AccountId(
    val value: UUID,
) {
    override fun toString() = "account:$value"

    companion object {
        fun new(clock: Clock) = AccountId(UuidV7.next(clock))
    }
}

@JvmInline
value class PersonId(
    val value: UUID,
) {
    override fun toString() = "person:$value"

    companion object {
        fun new(clock: Clock) = PersonId(UuidV7.next(clock))
    }
}

@JvmInline
value class MagicLinkId(
    val value: UUID,
) {
    override fun toString() = "magic-link:$value"

    companion object {
        fun new(clock: Clock) = MagicLinkId(UuidV7.next(clock))
    }
}

@JvmInline
value class ListingId(
    val value: UUID,
) {
    override fun toString() = "listing:$value"

    companion object {
        fun new(clock: Clock) = ListingId(UuidV7.next(clock))
    }
}

@JvmInline
value class OfferId(
    val value: UUID,
) {
    override fun toString() = "offer:$value"

    companion object {
        fun new(clock: Clock) = OfferId(UuidV7.next(clock))
    }
}

@JvmInline
value class TextId(
    val value: UUID,
) {
    override fun toString() = "text:$value"

    companion object {
        fun new(clock: Clock) = TextId(UuidV7.next(clock))
    }
}

object UuidV7 {
    private val random = SecureRandom()

    fun next(clock: Clock): UUID =
        Generators.timeBasedEpochRandomGenerator(random, ClockReading(clock)).generate()

    private class ClockReading(
        private val clock: Clock,
    ) : UUIDClock() {
        override fun currentTimeMillis(): Long = clock.millis()
    }
}
