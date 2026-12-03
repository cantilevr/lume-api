package com.lumeserve.api.platform.web

import tools.jackson.core.JsonParser
import tools.jackson.databind.BeanProperty
import tools.jackson.databind.DeserializationContext
import tools.jackson.databind.JavaType
import tools.jackson.databind.ValueDeserializer

class ChangeDeserializer private constructor(
    private val inner: ValueDeserializer<Any>?,
) : ValueDeserializer<Change<*>>() {
    constructor() : this(null)

    override fun createContextual(
        context: DeserializationContext,
        property: BeanProperty?,
    ): ValueDeserializer<*> {
        val type: JavaType = property?.type ?: context.contextualType
        return ChangeDeserializer(
            context.findContextualValueDeserializer(type.containedType(0), property),
        )
    }

    override fun deserialize(
        parser: JsonParser,
        context: DeserializationContext,
    ): Change<*> =
        Change.Set(
            checkNotNull(inner) {
                "Change was read without its type"
            }.deserialize(parser, context),
        )

    override fun getNullValue(context: DeserializationContext): Change<*> = Change.Clear

    override fun getAbsentValue(context: DeserializationContext): Change<*> = Change.Keep
}
