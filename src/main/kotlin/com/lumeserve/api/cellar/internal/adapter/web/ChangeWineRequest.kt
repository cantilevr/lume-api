package com.lumeserve.api.cellar.internal.adapter.web

import com.lumeserve.api.listing.ListingRules
import com.lumeserve.api.shared.Money
import io.swagger.v3.oas.annotations.extensions.Extension
import io.swagger.v3.oas.annotations.extensions.ExtensionProperty
import io.swagger.v3.oas.annotations.media.ArraySchema
import io.swagger.v3.oas.annotations.media.Schema
import java.util.UUID

data class ChangeWineRequest(
    val version: Long,
    @field:Schema(ref = "#/components/schemas/cellar.producer")
    override val producer: String? = null,
    @field:Schema(ref = "#/components/schemas/cellar.region")
    override val region: String? = null,
    @field:Schema(ref = "#/components/schemas/cellar.grapes")
    override val grapes: List<String>,
    @field:Schema(ref = "#/components/schemas/cellar.vintage")
    override val vintage: Int? = null,
    @field:Schema(ref = "#/components/schemas/cellar.alcohol")
    override val alcohol: Int? = null,
    @field:Schema(ref = "#/components/schemas/listing.name")
    override val name: Map<String, String>? = null,
    @field:Schema(ref = "#/components/schemas/listing.description")
    override val notes: Map<String, String>? = null,
    @field:ArraySchema(
        maxItems = ListingRules.OFFERS_MAX,
        extensions = [
            Extension(
                properties = [
                    ExtensionProperty(
                        name = "x-value-type",
                        value = ListingRules.OFFERS,
                    ),
                ],
            ),
        ],
    )
    val offers: List<OfferRequest>,
) : WineFormRequest

data class OfferRequest(
    val id: UUID? = null,
    @field:Schema(ref = "#/components/schemas/listing.label")
    val label: Map<String, String>? = null,
    @field:Schema(ref = "#/components/schemas/listing.offer.volume")
    val volumeMl: Int,
    @field:Schema(ref = "#/components/schemas/listing.offer.units")
    val units: Int,
    @field:Schema(ref = "#/components/schemas/listing.offer.price")
    val price: Money,
)
