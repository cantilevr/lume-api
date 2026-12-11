package com.lumeserve.api.listing

import com.lumeserve.api.listing.internal.core.domain.Listing
import com.lumeserve.api.listing.internal.core.domain.Offer
import com.lumeserve.api.listing.internal.core.domain.error.ListingErrors

object ListingRules {
    const val NAME_MAX = Listing.NAME_MAX
    const val DESCRIPTION_MAX = Listing.DESCRIPTION_MAX
    const val LABEL_MAX = Offer.LABEL_MAX
    const val OFFERS_MAX = Listing.OFFERS_MAX

    /** The value type of a listing's offers, which the spec names in `x-value-type`. */
    const val OFFERS = "listing.offers"
}

object ListingCodes {
    const val LISTING_NOT_FOUND = ListingErrors.LISTING_NOT_FOUND
    const val NAME_TOO_LONG = ListingErrors.NAME_TOO_LONG
    const val DESCRIPTION_TOO_LONG = ListingErrors.DESCRIPTION_TOO_LONG
    const val LABEL_TOO_LONG = ListingErrors.LABEL_TOO_LONG
    const val LANGUAGE_UNUSED = ListingErrors.LANGUAGE_UNUSED
    const val OFFERS_TOO_MANY = ListingErrors.OFFERS_TOO_MANY
    const val OFFER_NOT_FOUND = ListingErrors.OFFER_NOT_FOUND
    const val OFFER_REPEATED = ListingErrors.OFFER_REPEATED
    const val OFFER_DUPLICATE = ListingErrors.OFFER_DUPLICATE
    const val OFFER_PRICE_INVALID = ListingErrors.OFFER_PRICE_INVALID
    const val OFFER_UNITS_INVALID = ListingErrors.OFFER_UNITS_INVALID
    const val QUANTITY_INVALID = ListingErrors.QUANTITY_INVALID
    const val PHOTO_WRONG_TYPE = ListingErrors.PHOTO_WRONG_TYPE
    const val PHOTO_TOO_LARGE = ListingErrors.PHOTO_TOO_LARGE
    const val PHOTO_NOT_UPLOADED = ListingErrors.PHOTO_NOT_UPLOADED
}
