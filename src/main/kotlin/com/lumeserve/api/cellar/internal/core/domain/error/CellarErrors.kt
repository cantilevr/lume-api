package com.lumeserve.api.cellar.internal.core.domain.error

object CellarErrors {
    const val WINE_NOT_FOUND = "cellar.wine.not_found"
    const val WINE_INCOMPLETE = "cellar.wine.incomplete"
    const val PRODUCER_TOO_LONG = "cellar.producer.too_long"
    const val REGION_TOO_LONG = "cellar.region.too_long"
    const val GRAPE_REQUIRED = "cellar.grape.required"
    const val GRAPE_TOO_LONG = "cellar.grape.too_long"
    const val GRAPES_DUPLICATE = "cellar.grapes.duplicate"
    const val GRAPES_TOO_MANY = "cellar.grapes.too_many"
    const val VINTAGE_INVALID = "cellar.vintage.invalid"
    const val ALCOHOL_INVALID = "cellar.alcohol.invalid"
}
