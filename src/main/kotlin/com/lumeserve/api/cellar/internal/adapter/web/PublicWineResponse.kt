package com.lumeserve.api.cellar.internal.adapter.web

import com.lumeserve.api.cellar.internal.core.application.view.PublicOfferView
import com.lumeserve.api.cellar.internal.core.application.view.PublicWineView
import com.lumeserve.api.shared.Money
import io.swagger.v3.oas.annotations.media.Schema

data class PublicWineResponse(
    val id: String,
    val producer: String,
    val name: String,
    @field:Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    val region: String?,
    val grapes: List<String>,
    @field:Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    val vintage: Int?,
    val alcohol: Int,
    @field:Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    val notes: String?,
    val offers: List<PublicOfferResponse>,
    @field:Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    val photoUrl: String?,
    @field:Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    val sheetUrl: String?,
) {
    companion object {
        fun of(view: PublicWineView) =
            PublicWineResponse(
                view.id.value.toString(),
                view.producer,
                view.name,
                view.region,
                view.grapes,
                view.vintage,
                view.alcohol,
                view.notes,
                view.offers.map(PublicOfferResponse::of),
                view.photoUrl,
                view.sheetUrl,
            )
    }
}

data class PublicOfferResponse(
    val id: String,
    @field:Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    val label: String?,
    val volumeMl: Int,
    val units: Int,
    @field:Schema(ref = "#/components/schemas/money")
    val price: Money,
) {
    companion object {
        fun of(view: PublicOfferView) =
            PublicOfferResponse(
                view.id.value.toString(),
                view.label,
                view.volumeMl,
                view.units,
                view.price,
            )
    }
}
