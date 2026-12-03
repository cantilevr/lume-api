package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.platform.web.Change
import io.swagger.v3.oas.annotations.media.Schema

data class ChangeMeRequest(
    @field:Schema(ref = "#/components/schemas/language")
    val language: Change<String>,
)
