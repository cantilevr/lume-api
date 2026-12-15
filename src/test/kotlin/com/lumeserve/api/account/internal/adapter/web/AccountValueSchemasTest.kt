package com.lumeserve.api.account.internal.adapter.web

import com.lumeserve.api.account.internal.core.application.service.LogoFiles
import com.lumeserve.api.account.internal.core.domain.AccountName
import com.lumeserve.api.account.internal.core.domain.PhoneNumber
import com.lumeserve.api.account.internal.core.domain.Products
import com.lumeserve.api.account.internal.core.domain.PublicAddress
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
    fun `an address's schema carries its rules in its pattern, each refused as invalid`() {
        // given
        val schema = AccountValueSchemas().addressSchema()
        val pattern = Regex(checkNotNull(schema.pattern))
        val accepted =
            listOf(
                " Casa-Ferreira ",
                "abc",
                "a-1-b",
                "a".repeat(40),
                "a".repeat(40) + " ",
            )
        val refused =
            listOf(
                "ab",
                "ab ",
                "a".repeat(41),
                "-abc",
                "abc-",
                "a--b",
                "casa_ferreira",
                "casa ferreira",
            )

        // when, then
        listOf(ValueRules.REQUIRED, ValueRules.INVALID).map(schema::codeOf).toSet() shouldBe
            setOf("account.address.invalid")
        accepted.forEach {
            pattern.containsMatchIn(it) shouldBe true
            PublicAddress.of(it)
        }
        refused.forEach {
            pattern.containsMatchIn(it) shouldBe false
            refusalOf { PublicAddress.of(it) } shouldBe schema.codeOf(ValueRules.INVALID)
        }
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
                TextValueType(account.addressSchema(), PublicAddress::of, "a--b"),
            )
        }
    }
}
