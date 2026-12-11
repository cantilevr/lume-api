package com.lumeserve.api.listing.internal.core.domain.error

object ListingErrors {
    const val LISTING_NOT_FOUND = "listing.not_found"
    const val NAME_TOO_LONG = "listing.name.too_long"
    const val DESCRIPTION_TOO_LONG = "listing.description.too_long"
    const val LABEL_TOO_LONG = "listing.label.too_long"
    const val LANGUAGE_UNUSED = "listing.language.unused"
    const val OFFERS_TOO_MANY = "listing.offers.too_many"
    const val OFFER_NOT_FOUND = "listing.offer.not_found"
    const val OFFER_REPEATED = "listing.offer.repeated"
    const val OFFER_DUPLICATE = "listing.offer.duplicate"
    const val OFFER_PRICE_INVALID = "listing.offer.price_invalid"
    const val OFFER_UNITS_INVALID = "listing.offer.units_invalid"
    const val QUANTITY_INVALID = "listing.quantity.invalid"
    const val PHOTO_WRONG_TYPE = "listing.photo.wrong_type"
    const val PHOTO_TOO_LARGE = "listing.photo.too_large"
    const val PHOTO_NOT_UPLOADED = "listing.photo.not_uploaded"
}
