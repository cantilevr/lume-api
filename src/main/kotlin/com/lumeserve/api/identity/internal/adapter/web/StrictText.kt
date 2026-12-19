package com.lumeserve.api.identity.internal.adapter.web

import tools.jackson.core.JsonParser
import tools.jackson.core.JsonToken
import tools.jackson.databind.DeserializationContext
import tools.jackson.databind.ValueDeserializer

class StrictText : ValueDeserializer<String>() {
    override fun deserialize(
        parser: JsonParser,
        context: DeserializationContext,
    ): String =
        if (parser.currentToken() == JsonToken.VALUE_STRING) {
            parser.string
        } else {
            context.handleUnexpectedToken(String::class.java, parser) as String
        }
}
