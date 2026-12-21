package com.lumeserve.api.cellar.internal.adapter.mcp

import java.util.UUID

data class WineVersionInput(
    val wineId: UUID,
    val version: Long,
)
