package com.lumeserve.api.account.internal.adapter.web

import io.swagger.v3.oas.annotations.media.ArraySchema
import io.swagger.v3.oas.annotations.media.Schema

data class InviteRequest(
    val person: InvitePerson,
    val account: InviteAccount? = null,
)

data class InvitePerson(
    @field:Schema(ref = "#/components/schemas/email")
    val email: String,
    @field:Schema(ref = "#/components/schemas/identity.person.name")
    val name: String? = null,
    @field:Schema(ref = "#/components/schemas/language")
    val language: String? = null,
)

data class InviteAccount(
    @field:Schema(ref = "#/components/schemas/account.name")
    val name: String? = null,
    @field:ArraySchema(schema = Schema(ref = "#/components/schemas/account.product"))
    val products: List<String>? = null,
)

data class InvitedResponse(
    val account: String,
    val created: Boolean,
    val products: List<String>,
)
