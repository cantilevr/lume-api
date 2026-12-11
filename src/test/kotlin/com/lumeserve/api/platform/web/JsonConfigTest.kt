package com.lumeserve.api.platform.web

import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.Money
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tools.jackson.databind.exc.InvalidFormatException
import tools.jackson.databind.exc.MismatchedInputException
import tools.jackson.databind.json.JsonMapper
import java.util.UUID

class JsonConfigTest {
    private val json =
        JsonMapper
            .builder()
            .findAndAddModules()
            .also { JsonConfig().lumeJson().customize(it) }
            .build()

    @Test
    fun `money is written as its cents and its currency`() {
        json.writeValueAsString(Money.euros(1250)) shouldBe """{"cents":1250,"currency":"EUR"}"""
    }

    @Test
    fun `money is read from its cents and its currency`() {
        json.readValue("""{"cents": 1250, "currency": "EUR"}""", Money::class.java) shouldBe
            Money.euros(1250)
    }

    @Test
    fun `money in any other currency is refused where it's read`() {
        shouldThrow<InvalidFormatException> {
            json.readValue("""{"cents": 1250, "currency": "USD"}""", Money::class.java)
        }
    }

    @Test
    fun `languages are written as their keys, in order`() {
        json.writeValueAsString(Holder(Languages.of(listOf(Language.EN, Language.PT)))) shouldBe
            """{"languages":["en","pt"]}"""
    }

    @Test
    fun `a map keyed by language is written with the languages' keys`() {
        json.writeValueAsString(Texts(mapOf(Language.PT to "Tinto"))) shouldBe
            """{"values":{"pt":"Tinto"}}"""
    }

    @Test
    fun `a map keyed by language reads back as it was written`() {
        val texts = Texts(mapOf(Language.PT to "Tinto", Language.EN to "Red"))

        json.readValue(json.writeValueAsString(texts), Texts::class.java) shouldBe texts
    }

    @Test
    fun `a map key that isn't a language is refused where it's read`() {
        shouldThrow<InvalidFormatException> {
            json.readValue("""{"values": {"fr": "Rouge"}}""", Texts::class.java)
        }
    }

    @Test
    fun `an empty string where a UUID is expected is refused, never read as null`() {
        shouldThrow<MismatchedInputException> {
            json.readValue("""{"id": ""}""", Ids::class.java)
        }
    }

    private data class Ids(
        val id: UUID?,
    )

    private data class Texts(
        val values: Map<Language, String>,
    )

    private data class Holder(
        val languages: Languages,
    )
}
