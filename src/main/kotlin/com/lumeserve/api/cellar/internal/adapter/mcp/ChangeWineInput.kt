package com.lumeserve.api.cellar.internal.adapter.mcp

import com.lumeserve.api.cellar.internal.adapter.web.ChangeWineRequest
import java.util.UUID

data class ChangeWineInput(
    val wineId: UUID,
    val wine: ChangeWineRequest,
)
