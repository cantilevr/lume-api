package com.lumeserve.api.cellar.internal.adapter.web

import io.swagger.v3.oas.annotations.media.Schema

data class PreparePhotoUploadRequest(
    @field:Schema(ref = "#/components/schemas/listing.photo.content_type")
    val contentType: String,
    @field:Schema(ref = "#/components/schemas/listing.photo.size")
    val size: Long,
)
