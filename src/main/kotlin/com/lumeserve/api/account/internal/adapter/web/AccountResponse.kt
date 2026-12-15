package com.lumeserve.api.account.internal.adapter.web

import com.lumeserve.api.account.internal.core.application.view.AccountView
import io.swagger.v3.oas.annotations.media.ArraySchema
import io.swagger.v3.oas.annotations.media.Schema

data class AccountResponse(
    val id: String,
    @field:Schema(ref = "#/components/schemas/account.name")
    val name: String,
    @field:Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    val logoUrl: String?,
    @field:Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    val whatsapp: String?,
    @field:Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    val address: String?,
    @field:ArraySchema(schema = Schema(ref = "#/components/schemas/account.product"))
    val products: List<String>,
    @field:Schema(ref = "#/components/schemas/languages")
    val languages: List<String>,
    @field:ArraySchema(schema = Schema(ref = "#/components/schemas/Permission"))
    val permissions: List<String>,
    val version: Long,
) {
    companion object {
        fun of(view: AccountView) =
            AccountResponse(
                view.id.value.toString(),
                view.name,
                view.logoUrl,
                view.whatsapp,
                view.address,
                view.products.map { it.key }.sorted(),
                view.languages.values.map { it.key },
                view.permissions.map { it.key }.sorted(),
                view.version,
            )
    }
}
