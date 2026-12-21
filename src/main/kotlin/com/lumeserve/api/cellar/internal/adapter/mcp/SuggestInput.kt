package com.lumeserve.api.cellar.internal.adapter.mcp

import com.lumeserve.api.cellar.internal.core.application.port.SuggestionField
import io.swagger.v3.oas.annotations.media.Schema
import tools.jackson.core.JsonParser
import tools.jackson.databind.DeserializationContext
import tools.jackson.databind.ValueDeserializer
import tools.jackson.databind.annotation.JsonDeserialize

data class SuggestInput(
    @field:Schema(type = "string", allowableValues = ["producer", "region", "grape"])
    @field:JsonDeserialize(using = SuggestionFieldKey::class)
    val field: SuggestionField,
    val prefix: String,
)

class SuggestionFieldKey : ValueDeserializer<SuggestionField>() {
    override fun deserialize(
        parser: JsonParser,
        context: DeserializationContext,
    ): SuggestionField {
        val key = parser.valueAsString
        return SuggestionField.of(key.orEmpty())
            ?: context.handleWeirdStringValue(SuggestionField::class.java, key, "not a field")
                as SuggestionField
    }
}
