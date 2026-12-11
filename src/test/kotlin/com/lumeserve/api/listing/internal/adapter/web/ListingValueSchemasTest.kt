package com.lumeserve.api.listing.internal.adapter.web

import com.lumeserve.api.listing.ListingCodes
import com.lumeserve.api.listing.ListingRules
import com.lumeserve.api.listing.internal.core.domain.Listing
import com.lumeserve.api.listing.internal.core.domain.Offer
import com.lumeserve.api.listing.internal.core.domain.Quantity
import com.lumeserve.api.listing.internal.core.domain.QuantityUnit
import com.lumeserve.api.listing.internal.core.domain.error.ListingErrors
import com.lumeserve.api.platform.testing.refusalOf
import com.lumeserve.api.platform.web.ValueRules
import com.lumeserve.api.platform.web.ValueSchema
import com.lumeserve.api.shared.Money
import com.lumeserve.api.shared.OfferId
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.util.UUID

class ListingValueSchemasTest {
    @Test
    fun `the number schemas name in x-codes the codes their rules refuse with`() {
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
    fun `an offer's price names in x-codes the code it refuses with`() {
        // given
        val cents = ListingValueSchemas().offerPriceSchema().fields.getValue("cents")
        check(cents is ValueSchema.Number)
        val tooLittle = checkNotNull(cents.minimum) - 1

        // when, then
        cents.codes.keys shouldBe setOf(ValueRules.REQUIRED, ValueRules.TOO_SMALL)
        refusalOf {
            Offer.of(OfferId(UUID.randomUUID()), null, null, 1, Money.euros(tooLittle))
        } shouldBe cents.codeOf(ValueRules.TOO_SMALL)
    }

    @Test
    fun `the text schemas hold the domain's limits, refused with their own codes`() {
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
    fun `offers' value type names the code a listing refuses one too many with`() {
        // given
        val code = "${ListingRules.OFFERS}.${ValueRules.TOO_MANY}"

        // when, then
        code shouldBe ListingCodes.OFFERS_TOO_MANY
    }
}
