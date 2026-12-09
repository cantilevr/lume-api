package com.lumeserve.api.platform.web

import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.Money
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tools.jackson.databind.exc.InvalidFormatException
import tools.jackson.databind.json.JsonMapper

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

    private data class Holder(
        val languages: Languages,
    )
}
