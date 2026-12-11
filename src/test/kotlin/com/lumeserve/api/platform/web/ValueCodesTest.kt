package com.lumeserve.api.platform.web

import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.testing.TextValueType
import com.lumeserve.api.platform.testing.refusalOf
import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Languages
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource

class ValueCodesTest {
    @ParameterizedTest(name = "{0}")
    @MethodSource("values")
    fun `a value type refuses with the codes its schema's rules name`(value: TextValueType) {
        value.refusesWithItsSchemasCodes()
    }

    @Test
    fun `languages refuse with the codes their schema's rules name`() {
        // given
        val schema = ValueSchemas().languagesSchema()

        // when, then
        refusalOf { Languages.of(null) } shouldBe schema.codeOf(ValueRules.REQUIRED)
        refusalOf { Languages.of(emptyList()) } shouldBe schema.codeOf(ValueRules.REQUIRED)
        refusalOf { Languages.of(listOf(Language.PT, Language.PT)) } shouldBe
            schema.codeOf(ValueRules.DUPLICATE)
        schema.maxItems shouldBe 2
    }

    @Test
    fun `money has no minimum, and its fields refuse as a malformed field`() {
        // given
        val money = ValueSchemas().moneySchema()
        val cents = money.fields.getValue("cents")
        val currency = money.fields.getValue("currency")
        check(cents is ValueSchema.Number)

        // when, then
        cents.minimum shouldBe null
        cents.codes shouldBe mapOf(ValueRules.REQUIRED to PlatformErrors.REQUEST_FIELD_MALFORMED)
        currency.codes shouldBe
            mapOf(
                ValueRules.REQUIRED to PlatformErrors.REQUEST_FIELD_MALFORMED,
                ValueRules.INVALID to PlatformErrors.REQUEST_FIELD_MALFORMED,
            )
    }

    companion object {
        @JvmStatic
        fun values(): List<TextValueType> {
            val shared = ValueSchemas()
            return listOf(
                TextValueType(shared.emailSchema(), Email::of, "not-an-address") { max ->
                    "a".repeat(max) + "@lume.pt"
                },
                TextValueType(shared.languageSchema(), Language::of, "fr"),
            )
        }
    }
}
