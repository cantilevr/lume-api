package com.lumeserve.api.cellar.internal.adapter.web

import com.lumeserve.api.shared.Money
import io.swagger.v3.oas.annotations.media.ArraySchema
import io.swagger.v3.oas.annotations.media.Schema

data class AddWineRequest(
    @field:Schema(ref = "#/components/schemas/cellar.producer")
    val producer: String? = null,
    @field:Schema(ref = "#/components/schemas/cellar.region")
    val region: String? = null,
    @field:ArraySchema(schema = Schema(ref = "#/components/schemas/cellar.grape"))
    val grapes: List<String>,
    @field:Schema(ref = "#/components/schemas/cellar.vintage")
    val vintage: Int? = null,
    @field:Schema(ref = "#/components/schemas/cellar.alcohol")
    val alcohol: Int? = null,
    @field:Schema(ref = "#/components/schemas/listing.name")
    val name: Map<String, String>? = null,
    @field:Schema(ref = "#/components/schemas/listing.description")
    val notes: Map<String, String>? = null,
    val offers: List<NewOfferRequest>,
)

data class NewOfferRequest(
    @field:Schema(ref = "#/components/schemas/listing.label")
    val label: Map<String, String>? = null,
    @field:Schema(ref = "#/components/schemas/listing.offer.volume")
    val volumeMl: Int,
    @field:Schema(ref = "#/components/schemas/listing.offer.units")
    val units: Int,
    @field:Schema(ref = "#/components/schemas/listing.offer.price")
    val price: Money,
)
