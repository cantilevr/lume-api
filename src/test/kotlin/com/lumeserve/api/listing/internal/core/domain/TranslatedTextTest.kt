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
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import java.util.UUID
import com.lumeserve.api.listing.TranslatedText as FrontText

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
        fun `takes the limit, trimmed, and refuses one more with its code, at its language`() {
            // when
            val longest = text(PT to " ${"a".repeat(10)} ")
            val tooLong = shouldThrow<InvalidValue> { text(PT to "Tinto", EN to "a".repeat(11)) }

            // then
            longest?.values shouldBe mapOf(PT to "a".repeat(10))
            tooLong.code shouldBe "listing.name.too_long"
            tooLong.params shouldBe mapOf("max" to 10)
            tooLong.at shouldBe "en"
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

    @Nested
    inner class TheFrontDoorsCopy {
        @ParameterizedTest
        @MethodSource("com.lumeserve.api.listing.internal.core.domain.TranslatedTextTest#texts")
        fun `refuses and keeps the same texts as the domain's`(values: Map<Language, String?>?) {
            // when
            val domain =
                runCatching { TranslatedText.of(TextId(UUID.randomUUID()), values, 10, CODE) }
            val front = runCatching { FrontText.of(values, 10, CODE) }

            // then
            front.getOrNull()?.values shouldBe domain.getOrNull()?.values
            front.isSuccess shouldBe domain.isSuccess
            refusalOf(front) shouldBe refusalOf(domain)
        }

        @ParameterizedTest
        @MethodSource("com.lumeserve.api.listing.internal.core.domain.TranslatedTextTest#shown")
        fun `shows the same text as the domain's`(
            values: Map<Language, String>,
            language: Language,
            languages: List<Language>,
        ) {
            // given
            val domain = TranslatedText.of(TextId(UUID.randomUUID()), values, 10, CODE)
            val front = FrontText.of(values, 10, CODE)

            // when
            val shown = front?.shownIn(language, Languages.of(languages))

            // then
            shown shouldBe domain?.shownIn(language, Languages.of(languages))
        }
    }

    @Nested
    inner class Keeping {
        private val portuguese = Languages.of(listOf(PT))

        @Test
        fun `adds back the old text's languages the account no longer has, under the old id`() {
            // given
            val old = text(PT to "Tinto", EN to "Red").shouldNotBeNull()
            val new = text(PT to "Rosé")

            // when
            val kept = TranslatedText.keeping(new, old, portuguese)

            // then
            kept.shouldNotBeNull()
            kept.id shouldBe old.id
            kept.values shouldBe mapOf(PT to "Rosé", EN to "Red")
        }

        @Test
        fun `drops what the old text had in the account's languages`() {
            // given
            val old = text(PT to "Tinto", EN to "Red").shouldNotBeNull()
            val new = text(EN to "Rosé")

            // when
            val kept = TranslatedText.keeping(new, old, Languages.of(listOf(PT, EN)))

            // then
            kept?.values shouldBe mapOf(EN to "Rosé")
        }

        @Test
        fun `keeps only the hidden languages when the text is cleared`() {
            // given
            val old = text(PT to "Tinto", EN to "Red").shouldNotBeNull()

            // when
            val kept = TranslatedText.keeping(null, old, portuguese)

            // then
            kept?.id shouldBe old.id
            kept?.values shouldBe mapOf(EN to "Red")
        }

        @Test
        fun `is none when cleared with nothing hidden`() {
            // given
            val old = text(PT to "Tinto")

            // when
            val kept = TranslatedText.keeping(null, old, portuguese)

            // then
            kept.shouldBeNull()
        }

        @Test
        fun `is the new text, with its own id, when there was none`() {
            // given
            val new = text(PT to "Tinto")

            // when
            val kept = TranslatedText.keeping(new, null, portuguese)

            // then
            kept shouldBe new
        }
    }

    companion object {
        private const val CODE = "listing.name.too_long"

        @JvmStatic
        fun texts(): List<Map<Language, String?>?> =
            listOf(
                null,
                emptyMap(),
                mapOf(PT to " ", EN to null),
                mapOf(PT to "  Tinto ", EN to "Red  "),
                mapOf(PT to " ${"a".repeat(10)} "),
                mapOf(PT to "Tinto", EN to "a".repeat(11)),
                mapOf(EN to "a".repeat(11), PT to "a".repeat(11)),
            )

        @JvmStatic
        fun shown(): List<Arguments> {
            val both = mapOf(PT to "Tinto", EN to "Red")
            return listOf(
                Arguments.of(both, EN, listOf(PT, EN)),
                Arguments.of(both, PT, listOf(EN, PT)),
                Arguments.of(mapOf(PT to "Tinto"), EN, listOf(EN, PT)),
                Arguments.of(mapOf(EN to "Red"), PT, listOf(PT)),
                Arguments.of(both, EN, listOf(PT)),
            )
        }

        private fun refusalOf(result: Result<*>) =
            (result.exceptionOrNull() as? InvalidValue)?.let { Triple(it.code, it.params, it.at) }
    }
}
