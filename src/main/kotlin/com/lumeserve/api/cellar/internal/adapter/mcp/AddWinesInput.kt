package com.lumeserve.api.cellar.internal.adapter.mcp

import com.lumeserve.api.cellar.internal.adapter.web.AddWineRequest
import com.lumeserve.api.cellar.internal.core.application.command.AddWines
import io.swagger.v3.oas.annotations.media.ArraySchema

data class AddWinesInput(
    @field:ArraySchema(minItems = 1, maxItems = AddWines.MAX)
    val wines: List<AddWineRequest>,
)
