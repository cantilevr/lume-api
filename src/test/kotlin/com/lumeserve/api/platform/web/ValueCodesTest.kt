package com.lumeserve.api.platform.web

import com.lumeserve.api.account.internal.adapter.web.AccountValueSchemas
import com.lumeserve.api.account.internal.core.domain.AccountName
import com.lumeserve.api.account.internal.core.domain.Products
import com.lumeserve.api.identity.PersonName
import com.lumeserve.api.identity.internal.adapter.web.IdentityValueSchemas
import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.InvalidValue
import com.lumeserve.api.shared.Language
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource

class ValueCodesTest {
    @ParameterizedTest(name = "{0}")
    @MethodSource("values")
    fun `a value type refuses with the codes its schema's rules name`(value: ValueType) {
        val schema = value.schema

        refusalOf { value.of(null) } shouldBe "${schema.name}.required"
        refusalOf { value.of("   ") } shouldBe "${schema.name}.required"
        schema.maxLength?.let { max ->
            refusalOf { value.of(value.longerThan(max)) } shouldBe
                "${schema.name}.too_long"
        }
        if (schema.format != null || schema.pattern != null || schema.values != null) {
            refusalOf { value.of(value.invalid) } shouldBe "${schema.name}.invalid"
        }
    }

    private fun refusalOf(build: () -> Any): String = shouldThrow<InvalidValue> { build() }.code

    class ValueType(
        val schema: ValueSchema,
        val of: (String?) -> Any,
        val invalid: String,
        val longerThan: (Int) -> String = { "" },
    ) {
        override fun toString() = schema.name
    }

    companion object {
        @JvmStatic
        fun values(): List<ValueType> {
            val shared = ValueSchemas()
            val account = AccountValueSchemas()
            val identity = IdentityValueSchemas()
            return listOf(
                ValueType(shared.emailSchema(), Email::of, "not-an-address") { max ->
                    "a".repeat(max) +
                        "@lume.pt"
                },
                ValueType(shared.languageSchema(), Language::of, "fr"),
                ValueType(account.accountNameSchema(), AccountName::of, "") { max ->
                    "a".repeat(max + 1)
                },
                ValueType(identity.personNameSchema(), PersonName::of, "") { max ->
                    "a".repeat(max + 1)
                },
                ValueType(account.productSchema(), Products::of, "billing"),
            )
        }
    }
}
