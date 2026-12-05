package com.lumeserve.api.account.internal.adapter.web

import com.lumeserve.api.platform.web.Change
import io.swagger.v3.oas.annotations.media.Schema

data class ChangeAccountDetailsRequest(
    val version: Long,
    @field:Schema(ref = "#/components/schemas/account.name")
    val name: Change<String>,
    @field:Schema(ref = "#/components/schemas/account.whatsapp")
    val whatsapp: Change<String?>,
)
