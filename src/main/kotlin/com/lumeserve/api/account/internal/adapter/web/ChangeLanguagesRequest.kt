package com.lumeserve.api.account.internal.adapter.web

import io.swagger.v3.oas.annotations.media.Schema

data class ChangeLanguagesRequest(
    val version: Long,
    @field:Schema(ref = "#/components/schemas/languages")
    val languages: List<String>,
)
