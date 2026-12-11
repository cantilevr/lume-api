package com.lumeserve.api.account.internal.adapter.web

import com.lumeserve.api.account.internal.core.application.service.LogoFiles
import com.lumeserve.api.account.internal.core.domain.AccountName
import com.lumeserve.api.account.internal.core.domain.PhoneNumber
import com.lumeserve.api.account.internal.core.domain.Products
import com.lumeserve.api.platform.testing.TextValueType
import com.lumeserve.api.platform.testing.refusalOf
import com.lumeserve.api.platform.web.ValueRules
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource

class AccountValueSchemasTest {
    @ParameterizedTest(name = "{0}")
    @MethodSource("values")
    fun `a value type refuses with the codes its schema's rules name`(value: TextValueType) {
        value.refusesWithItsSchemasCodes()
    }

    @Test
    fun `a WhatsApp number refuses what its schema's pattern refuses with its invalid code`() {
        // given
        val schema = AccountValueSchemas().whatsappSchema()

        // when, then
        refusalOf { PhoneNumber.of("12") } shouldBe schema.codeOf(ValueRules.INVALID)
    }

    @Test
    fun `the logo's schemas name the codes its rules refuse with`() {
        // given
        val account = AccountValueSchemas()
        val contentType = account.logoContentTypeSchema()
        val size = account.logoSizeSchema()
        val rules = LogoFiles.RULES

        // when, then
        refusalOf { rules.checkDeclared("", 1) } shouldBe contentType.codeOf(ValueRules.REQUIRED)
        refusalOf { rules.checkDeclared("image/gif", 1) } shouldBe
            contentType.codeOf(ValueRules.INVALID)
        contentType.values shouldBe rules.types.map { it.mediaType }
        refusalOf { rules.checkDeclared("image/png", rules.maxSize + 1) } shouldBe
            size.codeOf(ValueRules.TOO_LARGE)
        size.maximum shouldBe rules.maxSize
    }

    companion object {
        @JvmStatic
        fun values(): List<TextValueType> {
            val account = AccountValueSchemas()
            return listOf(
                TextValueType(account.accountNameSchema(), AccountName::of),
                TextValueType(account.productSchema(), Products::of, "billing"),
            )
        }
    }
}
