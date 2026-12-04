package com.lumeserve.api.account.internal.adapter.web

import com.lumeserve.api.account.internal.core.application.view.AdminAccountView
import io.swagger.v3.oas.annotations.media.ArraySchema
import io.swagger.v3.oas.annotations.media.Schema
import java.time.Instant

data class AdminAccountResponse(
    val id: String,
    @field:Schema(ref = "#/components/schemas/account.name")
    val name: String,
    @field:ArraySchema(schema = Schema(ref = "#/components/schemas/email"))
    val owners: List<String>,
    @field:ArraySchema(schema = Schema(ref = "#/components/schemas/account.product"))
    val products: List<String>,
    val openedAt: Instant,
) {
    companion object {
        fun of(view: AdminAccountView) =
            AdminAccountResponse(
                view.id.value.toString(),
                view.name,
                view.owners.map { it.value },
                view.products.map { it.key }.sorted(),
                view.openedAt,
            )
    }
}
