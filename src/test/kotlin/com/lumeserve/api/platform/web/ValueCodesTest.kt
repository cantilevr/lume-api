package com.lumeserve.api.platform.web

import com.lumeserve.api.account.internal.adapter.web.AccountValueSchemas
import com.lumeserve.api.account.internal.core.application.service.LogoFiles
import com.lumeserve.api.account.internal.core.domain.AccountName
import com.lumeserve.api.account.internal.core.domain.Products
import com.lumeserve.api.cellar.internal.adapter.web.CellarValueSchemas
import com.lumeserve.api.cellar.internal.core.domain.Alcohol
import com.lumeserve.api.cellar.internal.core.domain.Grape
import com.lumeserve.api.cellar.internal.core.domain.Grapes
import com.lumeserve.api.cellar.internal.core.domain.Producer
import com.lumeserve.api.cellar.internal.core.domain.Region
import com.lumeserve.api.cellar.internal.core.domain.Vintage
import com.lumeserve.api.identity.PersonName
import com.lumeserve.api.identity.internal.adapter.web.IdentityValueSchemas
import com.lumeserve.api.listing.ListingCodes
import com.lumeserve.api.listing.ListingRules
import com.lumeserve.api.listing.internal.adapter.web.ListingValueSchemas
import com.lumeserve.api.listing.internal.core.domain.Listing
import com.lumeserve.api.listing.internal.core.domain.Offer
import com.lumeserve.api.listing.internal.core.domain.Quantity
import com.lumeserve.api.listing.internal.core.domain.QuantityUnit
import com.lumeserve.api.listing.internal.core.domain.error.ListingErrors
import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.InvalidValue
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.Money
import com.lumeserve.api.shared.OfferId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import java.time.Year
import java.util.UUID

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

    @Test
    fun `a listing's photo schemas name the codes its rules refuse with`() {
        // given
        val listing = ListingValueSchemas()
        val contentType = listing.photoContentTypeSchema()
        val size = listing.photoSizeSchema()
        val rules = Listing.PHOTO_RULES

        // when, then
        refusalOf { rules.checkDeclared("", 1) } shouldBe contentType.codeOf(ValueRules.REQUIRED)
        refusalOf { rules.checkDeclared("image/gif", 1) } shouldBe
            contentType.codeOf(ValueRules.INVALID)
        contentType.values shouldBe rules.types.map { it.mediaType }
        refusalOf { rules.checkDeclared("image/png", rules.maxSize + 1) } shouldBe
            size.codeOf(ValueRules.TOO_LARGE)
        size.maximum shouldBe rules.maxSize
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
    fun `listing's number schemas name in x-codes the codes its rules refuse with`() {
        // given
        val listing = ListingValueSchemas()
        val units = listing.offerUnitsSchema()
        val volume = listing.offerVolumeSchema()
        val tooFewUnits = checkNotNull(units.minimum).toInt() - 1
        val tooLittle = checkNotNull(volume.minimum).toInt() - 1

        // when, then
        listOf(units, volume).forEach { it.codes.keys shouldBe setOf(ValueRules.TOO_SMALL) }
        refusalOf {
            Offer.of(OfferId(UUID.randomUUID()), null, null, tooFewUnits, Money.euros(100))
        } shouldBe units.codeOf(ValueRules.TOO_SMALL)
        refusalOf { Quantity.of(tooLittle, QuantityUnit.ML) } shouldBe
            volume.codeOf(ValueRules.TOO_SMALL)
    }

    @Test
    fun `an offer's price names in x-codes the code it refuses with, unlike money`() {
        // given
        val cents = ListingValueSchemas().offerPriceSchema().fields.getValue("cents")
        val money = ValueSchemas().moneySchema().fields.getValue("cents")
        check(cents is ValueSchema.Number && money is ValueSchema.Number)
        val tooLittle = checkNotNull(cents.minimum) - 1

        // when, then
        cents.codes.keys shouldBe setOf(ValueRules.REQUIRED, ValueRules.TOO_SMALL)
        refusalOf {
            Offer.of(OfferId(UUID.randomUUID()), null, null, 1, Money.euros(tooLittle))
        } shouldBe cents.codeOf(ValueRules.TOO_SMALL)
        money.minimum shouldBe null
    }

    @Test
    fun `listing's text schemas hold the domain's limits, refused with their own codes`() {
        // given
        val listing = ListingValueSchemas()

        // when, then
        listOf(
            Triple(listing.listingNameSchema(), Listing.NAME_MAX, ListingErrors.NAME_TOO_LONG),
            Triple(
                listing.listingDescriptionSchema(),
                Listing.DESCRIPTION_MAX,
                ListingErrors.DESCRIPTION_TOO_LONG,
            ),
            Triple(listing.listingLabelSchema(), Offer.LABEL_MAX, ListingErrors.LABEL_TOO_LONG),
        ).forEach { (schema, max, code) ->
            schema.maxLength shouldBe max
            schema.codeOf(ValueRules.TOO_LONG) shouldBe code
        }
    }

    @Test
    fun `cellar's text schemas hold the domain's limits, refused with their own codes`() {
        // given
        val cellar = CellarValueSchemas()

        // when, then
        listOf(
            Triple(cellar.producerSchema(), Producer.MAX) { raw: String -> Producer.of(raw) },
            Triple(cellar.regionSchema(), Region.MAX) { raw: String -> Region.of(raw) },
            Triple(cellar.grapeSchema(), Grape.MAX) { raw: String -> Grape.of(raw) },
        ).forEach { (schema, max, of) ->
            schema.maxLength shouldBe max
            refusalOf { checkNotNull(of("a".repeat(max + 1))) } shouldBe
                schema.codeOf(ValueRules.TOO_LONG)
        }
    }

    @Test
    fun `grapes refuse one too many with the code their schema's maxItems names`() {
        // given
        val schema = CellarValueSchemas().grapesSchema()
        val grapes = (0..schema.maxItems).map { Grape.of("Grape $it") }

        // when, then
        schema.maxItems shouldBe Grapes.MAX
        refusalOf { Grapes.of(grapes) } shouldBe schema.codeOf(ValueRules.TOO_MANY)
    }

    @Test
    fun `offers' value type names the code a listing refuses one too many with`() {
        // given
        val code = "${ListingRules.OFFERS}.${ValueRules.TOO_MANY}"

        // when, then
        code shouldBe ListingCodes.OFFERS_TOO_MANY
    }

    @Test
    fun `cellar's number schemas name in x-codes the codes their rules refuse with`() {
        // given
        val cellar = CellarValueSchemas()
        val vintage = cellar.vintageSchema()
        val alcohol = cellar.alcoholSchema()
        val today = Year.of(2026)

        // when, then
        vintage.maximum shouldBe null
        vintage.codes.keys shouldBe setOf(ValueRules.TOO_SMALL)
        alcohol.codes.keys shouldBe setOf(ValueRules.TOO_SMALL, ValueRules.TOO_LARGE)
        refusalOf { Vintage.of(checkNotNull(vintage.minimum).toInt() - 1, today) } shouldBe
            vintage.codeOf(ValueRules.TOO_SMALL)
        refusalOf { Alcohol.of(checkNotNull(alcohol.minimum).toInt() - 1) } shouldBe
            alcohol.codeOf(ValueRules.TOO_SMALL)
        refusalOf { Alcohol.of(checkNotNull(alcohol.maximum).toInt() + 1) } shouldBe
            alcohol.codeOf(ValueRules.TOO_LARGE)
    }

    private fun refusalOf(build: () -> Any): String = shouldThrow<InvalidValue> { build() }.code

    class ValueType(
        val schema: ValueSchema.Text,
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
                ValueType(CellarValueSchemas().grapeSchema(), Grape::of, "") { max ->
                    "a".repeat(max + 1)
                },
            )
        }
    }
}
