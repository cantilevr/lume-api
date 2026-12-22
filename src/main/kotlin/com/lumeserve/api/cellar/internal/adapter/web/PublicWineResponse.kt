package com.lumeserve.api.cellar.internal.adapter.web

import com.lumeserve.api.cellar.internal.core.application.view.PublicWineView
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
    val offers: List<OfferResponse>,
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
                view.offers.map(OfferResponse::of),
                view.photoUrl,
                view.sheetUrl,
            )
    }
}
