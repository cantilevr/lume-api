package com.lumeserve.api.cellar.internal.core.domain

import com.lumeserve.api.shared.InvalidValue
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class ProducerTest {
    @Nested
    inner class Of {
        @Test
        fun `trims the producer`() {
            Producer.of("  Quinta do Crasto ")?.value shouldBe "Quinta do Crasto"
        }

        @Test
        fun `is none when blank or missing`() {
            Producer.of("   ").shouldBeNull()
            Producer.of(null).shouldBeNull()
        }

        @Test
        fun `takes 120 characters and refuses 121`() {
            // when
            val longest = Producer.of("a".repeat(120))
            val tooLong = shouldThrow<InvalidValue> { Producer.of("a".repeat(121)) }

            // then
            longest?.value?.length shouldBe 120
            tooLong.code shouldBe "cellar.producer.too_long"
            tooLong.params shouldBe mapOf("max" to 120)
        }
    }
}
