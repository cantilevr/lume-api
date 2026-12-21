package com.lumeserve.api.cellar.internal.adapter.mcp

import com.lumeserve.api.cellar.internal.adapter.web.WineFiltersRequest
import com.lumeserve.api.platform.web.PageRequest
import io.swagger.v3.oas.annotations.media.Schema

data class ListWinesInput(
    @field:Schema(requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    val filters: WineFiltersRequest = WineFiltersRequest(),
    val after: String? = null,
    @field:Schema(
        minimum = PageRequest.MIN_LIMIT.toString(),
        maximum = PageRequest.MAX_LIMIT.toString(),
        defaultValue = PageRequest.DEFAULT_LIMIT.toString(),
    )
    val limit: Int? = null,
    @field:Schema(defaultValue = "false")
    val count: Boolean? = null,
)
