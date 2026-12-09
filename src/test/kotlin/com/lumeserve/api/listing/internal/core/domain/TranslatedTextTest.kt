package com.lumeserve.api.listing.internal.core.domain

import com.lumeserve.api.shared.InvalidValue
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Language.EN
import com.lumeserve.api.shared.Language.PT
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.TextId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.util.UUID

class TranslatedTextTest {
    private fun text(vararg values: Pair<Language, String?>) =
        TranslatedText.of(TextId(UUID.randomUUID()), mapOf(*values), 10, "listing.name.too_long")

    @Nested
    inner class Of {
        @Test
        fun `trims each text`() {
            // when
            val text = text(PT to "  Tinto ", EN to "Red  ")

            // then
            text?.values shouldBe mapOf(PT to "Tinto", EN to "Red")
        }

        @Test
        fun `drops a blank text`() {
            // when
            val text = text(PT to "Tinto", EN to "   ")

            // then
            text?.values shouldBe mapOf(PT to "Tinto")
            text?.languages shouldBe setOf(PT)
        }

        @Test
        fun `is none when every text is blank or missing`() {
            // when
            val blank = text(PT to " ", EN to null)
            val missing =
                TranslatedText.of(
                    TextId(UUID.randomUUID()),
                    null,
                    10,
                    "listing.name.too_long",
                )

            // then
            blank.shouldBeNull()
            missing.shouldBeNull()
        }

        @Test
        fun `takes the limit, trimmed, and refuses one more with its code`() {
            // when
            val longest = text(PT to " ${"a".repeat(10)} ")
            val tooLong = shouldThrow<InvalidValue> { text(EN to "a".repeat(11)) }

            // then
            longest?.values shouldBe mapOf(PT to "a".repeat(10))
            tooLong.code shouldBe "listing.name.too_long"
            tooLong.params shouldBe mapOf("max" to 10)
        }
    }

    @Nested
    inner class ShownIn {
        private val both = text(PT to "Tinto", EN to "Red").shouldNotBeNull()
        private val portugueseOnly = text(PT to "Tinto").shouldNotBeNull()
        private val englishOnly = text(EN to "Red").shouldNotBeNull()

        @Test
        fun `answers the language asked`() {
            // when
            val english = both.shownIn(EN, Languages.of(listOf(PT, EN)))

            // then
            english shouldBe "Red"
        }

        @Test
        fun `falls back to the account's other language`() {
            // when
            val fallback = portugueseOnly.shownIn(EN, Languages.of(listOf(EN, PT)))

            // then
            fallback shouldBe "Tinto"
        }

        @Test
        fun `never answers in a language the account doesn't have`() {
            // when
            val hidden = englishOnly.shownIn(EN, Languages.of(listOf(PT)))
            val asked = both.shownIn(EN, Languages.of(listOf(PT)))

            // then
            hidden.shouldBeNull()
            asked shouldBe "Tinto"
        }
    }
}
