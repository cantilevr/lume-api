package com.lumeserve.api.platform.command

import org.springframework.core.ResolvableType
import org.springframework.stereotype.Component
import tools.jackson.databind.MapperFeature
import tools.jackson.databind.SerializationFeature
import tools.jackson.databind.json.JsonMapper
import java.security.MessageDigest

@Component
class CommandJson(
    private val json: JsonMapper,
) {
    private val sorted: JsonMapper =
        json
            .rebuild()
            .enable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY)
            .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
            .build()

    fun hash(
        name: String,
        command: Any,
    ): ByteArray =
        MessageDigest
            .getInstance("SHA-256")
            .digest("$name\n${sorted.writeValueAsString(command)}".toByteArray())

    fun write(result: Any?): String =
        if (result ==
            Unit
        ) {
            "null"
        } else {
            json.writeValueAsString(result)
        }

    fun read(
        result: String,
        type: ResolvableType,
    ): Any? =
        if (type.resolve() == Unit::class.java) {
            Unit
        } else {
            json.readValue<Any?>(result, json.typeFactory.constructType(type.type))
        }
}
