package com.lumeserve.api.account.internal.adapter.web

import io.swagger.v3.oas.annotations.media.Schema

data class ClaimAddressRequest(
    @field:Schema(ref = "#/components/schemas/account.address")
    val address: String,
)
