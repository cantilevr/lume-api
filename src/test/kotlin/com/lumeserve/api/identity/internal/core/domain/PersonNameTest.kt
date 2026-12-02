package com.lumeserve.api.identity.internal.core.domain

import com.lumeserve.api.shared.InvalidValue
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import com.lumeserve.api.identity.PersonName as FrontName

class PersonNameTest {
    @Nested
    inner class Of {
        @Test
        fun `keeps a name, trimmed`() {
            // when
            val name = PersonName.of("  Ana Sousa ")

            // then
            name.value shouldBe "Ana Sousa"
        }

        @Test
        fun `refuses no name, or only spaces`() {
            // when
            val missing = shouldThrow<InvalidValue> { PersonName.of(null) }
            val blank = shouldThrow<InvalidValue> { PersonName.of("   ") }

            // then
            missing.code shouldBe "identity.person.name.required"
            blank.code shouldBe "identity.person.name.required"
        }

        @Test
        fun `takes 80 characters and refuses 81`() {
            // when
            val longest = PersonName.of("a".repeat(80))
            val tooLong = shouldThrow<InvalidValue> { PersonName.of("a".repeat(81)) }

            // then
            longest.value.length shouldBe 80
            tooLong.code shouldBe "identity.person.name.too_long"
            tooLong.params shouldBe mapOf("max" to 80)
        }
    }

    @Nested
    inner class ToString {
        @Test
        fun `doesn't print the name`() {
            // when
            val printed = PersonName.of("Ana Sousa").toString()

            // then
            printed shouldBe "PersonName(***)"
        }
    }

    @Nested
    inner class TheFrontDoorsCopy {
        @ParameterizedTest
        @MethodSource("com.lumeserve.api.identity.internal.core.domain.PersonNameTest#names")
        fun `refuses and keeps the same names as the domain's`(raw: String?) {
            // when
            val domain = runCatching { PersonName.of(raw) }
            val front = runCatching { FrontName.of(raw) }

            // then
            front.getOrNull()?.value shouldBe domain.getOrNull()?.value
            (front.exceptionOrNull() as? InvalidValue)?.code shouldBe
                (domain.exceptionOrNull() as? InvalidValue)?.code
            (front.exceptionOrNull() as? InvalidValue)?.params shouldBe
                (domain.exceptionOrNull() as? InvalidValue)?.params
        }
    }

    companion object {
        @JvmStatic
        fun names(): List<String?> =
            listOf(null, "", "   ", " Ana ", "a".repeat(80), "a".repeat(81))
    }
}
