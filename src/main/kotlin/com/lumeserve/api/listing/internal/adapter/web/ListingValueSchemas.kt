package com.lumeserve.api.listing.internal.adapter.web

import com.lumeserve.api.listing.internal.core.domain.Listing
import com.lumeserve.api.listing.internal.core.domain.Offer
import com.lumeserve.api.listing.internal.core.domain.error.ListingErrors
import com.lumeserve.api.platform.web.ValueRules
import com.lumeserve.api.platform.web.ValueSchema
import com.lumeserve.api.platform.web.ValueSchemas
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class ListingValueSchemas {
    @Bean
    fun listingNameSchema(): ValueSchema.Text =
        ValueSchema.Text("listing.name", maxLength = Listing.NAME_MAX)

    @Bean
    fun listingDescriptionSchema(): ValueSchema.Text =
        ValueSchema.Text("listing.description", maxLength = Listing.DESCRIPTION_MAX)

    @Bean
    fun listingLabelSchema(): ValueSchema.Text =
        ValueSchema.Text("listing.label", maxLength = Offer.LABEL_MAX)

    @Bean
    fun offerUnitsSchema(): ValueSchema.Number =
        ValueSchema.Number(
            "listing.offer.units",
            minimum = 1,
            codes = mapOf(ValueRules.TOO_SMALL to ListingErrors.OFFER_UNITS_INVALID),
        )

    @Bean
    fun offerVolumeSchema(): ValueSchema.Number =
        ValueSchema.Number(
            "listing.offer.volume",
            minimum = 1,
            codes = mapOf(ValueRules.TOO_SMALL to ListingErrors.QUANTITY_INVALID),
        )

    @Bean
    fun offerPriceSchema(): ValueSchema.Fields =
        ValueSchemas.moneyOf(
            "listing.offer.price",
            minimumCents = 1,
            codes = mapOf(ValueRules.TOO_SMALL to ListingErrors.OFFER_PRICE_INVALID),
        )

    @Bean
    fun photoContentTypeSchema(): ValueSchema.Text =
        ValueSchema.Text(
            "listing.photo.content_type",
            values = Listing.PHOTO_RULES.types.map { it.mediaType },
            codes =
                mapOf(
                    ValueRules.REQUIRED to ListingErrors.PHOTO_WRONG_TYPE,
                    ValueRules.INVALID to ListingErrors.PHOTO_WRONG_TYPE,
                ),
        )

    @Bean
    fun photoSizeSchema(): ValueSchema.Number =
        ValueSchema.Number(
            "listing.photo.size",
            maximum = Listing.PHOTO_RULES.maxSize,
            codes = mapOf(ValueRules.TOO_LARGE to ListingErrors.PHOTO_TOO_LARGE),
        )
}
