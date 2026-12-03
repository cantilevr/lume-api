package com.lumeserve.api.platform.web

import tools.jackson.core.JsonGenerator
import tools.jackson.databind.SerializationContext
import tools.jackson.databind.ValueSerializer

class ChangeSerializer : ValueSerializer<Change<*>>() {
    override fun serialize(
        value: Change<*>,
        generator: JsonGenerator,
        context: SerializationContext,
    ) {
        generator.writeStartObject()
        when (value) {
            Change.Keep -> {
                generator.writeStringProperty(KIND, "keep")
            }

            Change.Clear -> {
                generator.writeStringProperty(KIND, "clear")
            }

            is Change.Set -> {
                generator.writeStringProperty(KIND, "set")
                generator.writeName(VALUE)
                context.writeValue(generator, value.value)
            }
        }
        generator.writeEndObject()
    }

    private companion object {
        const val KIND = "change"
        const val VALUE = "value"
    }
}
