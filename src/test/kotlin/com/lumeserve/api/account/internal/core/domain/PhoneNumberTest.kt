package com.lumeserve.api.account.internal.core.domain

import com.lumeserve.api.shared.InvalidValue
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class PhoneNumberTest {
    @Nested
    inner class Of {
        @Test
        fun `keeps an international number without its spaces`() {
            // when
            val number = PhoneNumber.of("+351 912 345 678")

            // then
            number.international shouldBe "+351912345678"
        }

        @ParameterizedTest
        @ValueSource(
            strings = [
                "912345678",
                "00351912345678",
                "+0351912345678",
                "+351-912-345-678",
                "+1234567",
                "+1234567890123456",
                "",
                " ",
            ],
        )
        fun `refuses a number that isn't in international form`(raw: String) {
            // when
            val refused = shouldThrow<InvalidValue> { PhoneNumber.of(raw) }

            // then
            refused.code shouldBe "account.whatsapp.invalid"
        }

        @Test
        fun `refuses no number`() {
            // when
            val refused = shouldThrow<InvalidValue> { PhoneNumber.of(null) }

            // then
            refused.code shouldBe "account.whatsapp.invalid"
        }
    }

    @Nested
    inner class ToString {
        @Test
        fun `hides the number`() {
            // when
            val printed = PhoneNumber.of("+351912345678").toString()

            // then
            printed shouldBe "PhoneNumber(***)"
        }
    }
}
