package com.lumeserve.api.account.internal.adapter.web

import io.swagger.v3.oas.annotations.media.Schema

data class PrepareLogoUploadRequest(
    @field:Schema(ref = "#/components/schemas/account.logo.content_type")
    val contentType: String,
    @field:Schema(ref = "#/components/schemas/account.logo.size")
    val size: Long,
)
