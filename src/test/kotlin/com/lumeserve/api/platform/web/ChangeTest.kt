package com.lumeserve.api.platform.web

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class ChangeTest {
    @Test
    fun `keep answers the current value`() {
        Change.Keep.or("pt") shouldBe "pt"
    }

    @Test
    fun `set answers its value`() {
        Change.Set("en").or("pt") shouldBe "en"
    }

    @Test
    fun `clear answers none`() {
        val change: Change<String?> = Change.Clear

        change.or("pt") shouldBe null
    }
}
