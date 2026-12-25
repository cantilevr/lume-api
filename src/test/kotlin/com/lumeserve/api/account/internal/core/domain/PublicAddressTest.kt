package com.lumeserve.api.account.internal.core.domain

import com.lumeserve.api.shared.InvalidValue
import com.lumeserve.api.shared.Module
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class PublicAddressTest {
    @Nested
    inner class Of {
        @Test
        fun `trims and lowercases the address`() {
            // when
            val address = PublicAddress.of("  Casa-Ferreira-2  ")

            // then
            address.value shouldBe "casa-ferreira-2"
        }

        @ParameterizedTest
        @ValueSource(strings = ["abc", "a1b", "123", "a-b", "tasca-do-chico"])
        fun `accepts lowercase letters, digits and single hyphens`(raw: String) {
            // when
            val address = PublicAddress.of(raw)

            // then
            address.value shouldBe raw
        }

        @Test
        fun `accepts 40 characters`() {
            // given
            val raw = "a".repeat(40)

            // when
            val address = PublicAddress.of(raw)

            // then
            address.value shouldBe raw
        }

        @ParameterizedTest
        @ValueSource(
            strings = [
                "",
                "   ",
                "ab",
                "-abc",
                "abc-",
                "a--b",
                "casa ferreira",
                "casa_ferreira",
                "casa.ferreira",
                "adega-são-joão",
                "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
            ],
        )
        fun `refuses an address that isn't 3 to 40 letters, digits and single hyphens`(
            raw: String,
        ) {
            // when
            val refused = shouldThrow<InvalidValue> { PublicAddress.of(raw) }

            // then
            refused.code shouldBe "account.address.invalid"
        }

        @Test
        fun `refuses no address`() {
            // when
            val refused = shouldThrow<InvalidValue> { PublicAddress.of(null) }

            // then
            refused.code shouldBe "account.address.invalid"
        }

        @ParameterizedTest
        @ValueSource(
            strings =
                [
                    "cellar",
                    "menu",
                    "restaurant-apps",
                    "www",
                    "API",
                    " admin ",
                    "assets",
                    "health",
                    "Health",
                    "fail",
                    "FAIL",
                ],
        )
        fun `refuses one of lume's own words`(raw: String) {
            // when
            val refused = shouldThrow<InvalidValue> { PublicAddress.of(raw) }

            // then
            refused.code shouldBe "account.address.reserved"
        }
    }

    @Nested
    inner class Reserved {
        @Test
        fun `holds every module's key and lume's own words`() {
            // then
            PublicAddress.RESERVED shouldContainAll
                Module.entries.map { it.key } +
                listOf(
                    "www",
                    "api",
                    "admin",
                    "app",
                    "console",
                    "files",
                    "help",
                    "status",
                    "mail",
                    "static",
                    "assets",
                    "health",
                    "fail",
                )
        }
    }

    @Nested
    inner class Parse {
        @Test
        fun `answers the address, trimmed and lowercased`() {
            // when
            val address = PublicAddress.parse(" Casa-Ferreira ")

            // then
            address?.value shouldBe "casa-ferreira"
        }

        @ParameterizedTest
        @ValueSource(strings = ["", "ab", "a--b", "cellar", "www"])
        fun `answers none for an address it would refuse`(raw: String) {
            // when
            val address = PublicAddress.parse(raw)

            // then
            address shouldBe null
        }

        @Test
        fun `answers none for no address`() {
            // when
            val address = PublicAddress.parse(null)

            // then
            address shouldBe null
        }
    }
}
