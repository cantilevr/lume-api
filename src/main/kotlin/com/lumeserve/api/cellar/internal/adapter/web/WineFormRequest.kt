package com.lumeserve.api.cellar.internal.adapter.web

import com.lumeserve.api.shared.Money
import io.swagger.v3.oas.annotations.media.Schema

interface WineFormRequest {
    val producer: String?
    val region: String?
    val grapes: List<String>
    val vintage: Int?
    val alcohol: Int?
    val name: Map<String, String>?
    val notes: Map<String, String>?
    val offers: List<OfferRequest>
}

data class OfferRequest(
    @field:Schema(ref = "#/components/schemas/listing.offer.volume")
    val volumeMl: Int,
    @field:Schema(ref = "#/components/schemas/listing.offer.units")
    val units: Int,
    @field:Schema(ref = "#/components/schemas/listing.offer.price")
    val price: Money,
)
