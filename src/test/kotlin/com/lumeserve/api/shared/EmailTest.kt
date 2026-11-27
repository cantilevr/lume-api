package com.lumeserve.api.shared

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class EmailTest {
    @Test
    fun `an email is trimmed and lowercased`() {
        Email.of("  Ana@Example.PT ").value shouldBe "ana@example.pt"
    }

    @Test
    fun `an email hides itself when printed`() {
        Email.of("ana@example.pt").toString() shouldBe "Email(***)"
    }
}
