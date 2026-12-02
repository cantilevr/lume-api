package com.lumeserve.api.account.internal.core.domain

import com.lumeserve.api.shared.InvalidValue
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class AccountNameTest {
    @Nested
    inner class Of {
        @Test
        fun `keeps a name, trimmed`() {
            // when
            val name = AccountName.of("  Tasca do Zé ")

            // then
            name.value shouldBe "Tasca do Zé"
        }

        @Test
        fun `refuses no name, or only spaces`() {
            // when
            val missing = shouldThrow<InvalidValue> { AccountName.of(null) }
            val blank = shouldThrow<InvalidValue> { AccountName.of("   ") }

            // then
            missing.code shouldBe "account.name.required"
            blank.code shouldBe "account.name.required"
        }

        @Test
        fun `takes 80 characters and refuses 81`() {
            // when
            val longest = AccountName.of("a".repeat(80))
            val tooLong = shouldThrow<InvalidValue> { AccountName.of("a".repeat(81)) }

            // then
            longest.value.length shouldBe 80
            tooLong.code shouldBe "account.name.too_long"
            tooLong.params shouldBe mapOf("max" to 80)
        }
    }
}
