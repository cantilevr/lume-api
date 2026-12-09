package com.lumeserve.api.shared

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class LanguagesTest {
    @Test
    fun `the default is Portuguese alone`() {
        Languages.DEFAULT.values shouldBe listOf(Language.PT)
    }

    @Test
    fun `the main language is the first`() {
        val languages = Languages.of(listOf(Language.EN, Language.PT))

        languages.main shouldBe Language.EN
        languages.values shouldBe listOf(Language.EN, Language.PT)
    }

    @Test
    fun `languages have only the languages they hold`() {
        val languages = Languages.of(listOf(Language.EN))

        languages.has(Language.EN) shouldBe true
        languages.has(Language.PT) shouldBe false
    }
}
