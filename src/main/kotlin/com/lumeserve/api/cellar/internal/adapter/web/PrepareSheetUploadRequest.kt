package com.lumeserve.api.cellar.internal.adapter.web

import io.swagger.v3.oas.annotations.media.Schema

data class PrepareSheetUploadRequest(
    @field:Schema(ref = "#/components/schemas/cellar.sheet.content_type")
    val contentType: String,
    @field:Schema(ref = "#/components/schemas/cellar.sheet.size")
    val size: Long,
)
