package com.lumeserve.api.platform.testing

import com.lumeserve.api.platform.web.ValueRules
import com.lumeserve.api.platform.web.ValueSchema
import com.lumeserve.api.shared.InvalidValue
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe

fun refusalOf(build: () -> Any): String = shouldThrow<InvalidValue> { build() }.code

class TextValueType(
    val schema: ValueSchema.Text,
    val of: (String?) -> Any,
    val invalid: String? = null,
    val longerThan: (Int) -> String = { "a".repeat(it + 1) },
) {
    fun refusesWithItsSchemasCodes() {
        refusalOf { of(null) } shouldBe schema.codeOf(ValueRules.REQUIRED)
        refusalOf { of("   ") } shouldBe schema.codeOf(ValueRules.REQUIRED)
        schema.maxLength?.let { max ->
            refusalOf { of(longerThan(max)) } shouldBe schema.codeOf(ValueRules.TOO_LONG)
        }
        if (schema.format != null || schema.pattern != null || schema.values != null) {
            refusalOf { of(checkNotNull(invalid)) } shouldBe schema.codeOf(ValueRules.INVALID)
        }
    }

    override fun toString() = schema.name
}
