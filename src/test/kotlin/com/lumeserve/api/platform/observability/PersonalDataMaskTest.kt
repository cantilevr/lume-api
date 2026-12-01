package com.lumeserve.api.platform.observability

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class PersonalDataMaskTest {
    @Test
    fun `an email is masked wherever it sits in the text`() {
        PersonalDataMask.mask("Key (email)=(ana.silva@example.com) already exists") shouldBe
            "Key (email)=(***) already exists"
    }

    @Test
    fun `a phone number is masked, with or without its country code and separators`() {
        PersonalDataMask.mask("call +351 912 345 678") shouldBe "call ***"
        PersonalDataMask.mask("call 912345678.") shouldBe "call ***."
        PersonalDataMask.mask("call 912-345-678") shouldBe "call ***"
        PersonalDataMask.mask("call +44 20 7946 0958") shouldBe "call ***"
    }

    @Test
    fun `ids, dates, times and short numbers are left alone`() {
        val text =
            "account:0193f2a4-7b1c-7e45-9a3b-5c6d7e8f9a0b at 2026-12-01 10:15:00, " +
                "2026-12-01T10:15:00Z, port 8080, 42 rows, line 1234"

        PersonalDataMask.mask(text) shouldBe text
    }

    @Test
    fun `a phone number followed by a colon is masked whole`() {
        PersonalDataMask.mask("Number +351 912 345 678: unreachable") shouldBe
            "Number ***: unreachable"
    }

    @Test
    fun `an id whose middle groups are all digits is left alone`() {
        val id = "person:019fc8cc-1380-7441-8662-4f03040f8d63"

        PersonalDataMask.mask(id) shouldBe id
    }

    @Test
    fun `a date followed by a time is left alone`() {
        PersonalDataMask.mask("at 2026-12-01 10:15") shouldBe "at 2026-12-01 10:15"
    }

    @Test
    fun `a number longer than a phone number is left alone`() {
        PersonalDataMask.mask("1234567890123456") shouldBe "1234567890123456"
    }
}
