package com.lumeserve.api.cellar.internal.core.domain

import com.lumeserve.api.shared.InvalidValue
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class RegionTest {
    @Nested
    inner class Of {
        @Test
        fun `trims the region`() {
            Region.of(" Douro  ")?.value shouldBe "Douro"
        }

        @Test
        fun `is none when blank or missing`() {
            Region.of("").shouldBeNull()
            Region.of(null).shouldBeNull()
        }

        @Test
        fun `takes 120 characters and refuses 121`() {
            // when
            val longest = Region.of("a".repeat(120))
            val tooLong = shouldThrow<InvalidValue> { Region.of("a".repeat(121)) }

            // then
            longest?.value?.length shouldBe 120
            tooLong.code shouldBe "cellar.region.too_long"
            tooLong.params shouldBe mapOf("max" to 120)
        }
    }
}
