package com.lumeserve.api.platform.testing.fixtures.module

import com.lumeserve.api.platform.web.Change
import com.lumeserve.api.platform.web.ValueRules
import com.lumeserve.api.platform.web.ValueSchema
import io.swagger.v3.oas.annotations.media.Schema

object WidgetSchemas {
    const val NAME = "widget.name"
    const val SIZE = "widget.size"
    const val PARTS = "widget.parts"
    const val PARTS_TOO_FEW = "widget.parts_too_few"
    const val NAMES = "widget.names"

    val name = ValueSchema.Text(NAME, minLength = 1, maxLength = 40)
    val size = ValueSchema.Number(SIZE, minimum = 1, maximum = 99)
    val parts =
        ValueSchema.Number(
            PARTS,
            minimum = 2,
            codes = mapOf(ValueRules.TOO_SMALL to PARTS_TOO_FEW),
        )
    val names = ValueSchema.ListOf(NAMES, items = NAME, maxItems = 3)
}

data class WidgetRequest(
    @field:Schema(ref = "#/components/schemas/${WidgetSchemas.NAME}")
    val name: Map<String, String>,
    @field:Schema(ref = "#/components/schemas/${WidgetSchemas.NAME}")
    val nickname: Map<String, String>?,
    @field:Schema(ref = "#/components/schemas/${WidgetSchemas.SIZE}")
    val size: Long,
)

data class ChangeWidgetRequest(
    @field:Schema(ref = "#/components/schemas/${WidgetSchemas.NAME}")
    val name: Change<Map<String, String>>,
    @field:Schema(ref = "#/components/schemas/${WidgetSchemas.NAME}")
    val nickname: Change<Map<String, String>?>,
)
