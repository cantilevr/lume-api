package com.lumeserve.api.cellar.internal.core.domain

import com.lumeserve.api.shared.InvalidValue
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class GrapeTest {
    @Nested
    inner class Of {
        @Test
        fun `trims the grape`() {
            Grape.of(" Touriga Nacional ").value shouldBe "Touriga Nacional"
        }

        @Test
        fun `refuses a blank or missing grape`() {
            // when
            val blank = shouldThrow<InvalidValue> { Grape.of("  ") }
            val missing = shouldThrow<InvalidValue> { Grape.of(null) }

            // then
            blank.code shouldBe "cellar.grape.required"
            missing.code shouldBe "cellar.grape.required"
        }

        @Test
        fun `takes 120 characters and refuses 121`() {
            // when
            val longest = Grape.of("a".repeat(120))
            val tooLong = shouldThrow<InvalidValue> { Grape.of("a".repeat(121)) }

            // then
            longest.value.length shouldBe 120
            tooLong.code shouldBe "cellar.grape.too_long"
            tooLong.params shouldBe mapOf("max" to 120)
        }
    }
}
