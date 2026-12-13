package com.lumeserve.api.platform.web

import com.fasterxml.jackson.annotation.JsonInclude
import com.fasterxml.jackson.annotation.JsonInclude.Include.ALWAYS
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Module
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import tools.jackson.core.JsonGenerator
import tools.jackson.core.JsonParser
import tools.jackson.databind.DeserializationContext
import tools.jackson.databind.DeserializationFeature
import tools.jackson.databind.SerializationContext
import tools.jackson.databind.ValueDeserializer
import tools.jackson.databind.ValueSerializer
import tools.jackson.databind.cfg.CoercionAction
import tools.jackson.databind.cfg.CoercionInputShape
import tools.jackson.databind.module.SimpleModule
import tools.jackson.databind.type.LogicalType
import tools.jackson.databind.KeyDeserializer as JacksonKeyDeserializer

@Configuration
class JsonConfig {
    @Bean
    fun lumeJson(): JsonMapperBuilderCustomizer =
        JsonMapperBuilderCustomizer { builder ->
            builder
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .withCoercionConfig(LogicalType.OtherScalar) {
                    it.setCoercion(CoercionInputShape.EmptyString, CoercionAction.Fail)
                }.changeDefaultPropertyInclusion { JsonInclude.Value.construct(ALWAYS, ALWAYS) }
                .addModule(keys())
                .addModule(changes())
        }

    private fun changes(): SimpleModule =
        SimpleModule("lume-changes")
            .addDeserializer(Change::class.java, ChangeDeserializer())
            .addSerializer(Change::class.java, ChangeSerializer())

    private fun keys(): SimpleModule =
        SimpleModule("lume-keys")
            .addSerializer(Module::class.java, KeySerializer { it.key })
            .addDeserializer(
                Module::class.java,
                KeyDeserializer(Module::class.java) { Module.ofKey(it) },
            ).addSerializer(Language::class.java, KeySerializer { it.key })
            .addDeserializer(
                Language::class.java,
                KeyDeserializer(Language::class.java, ::languageOf),
            ).addKeySerializer(Language::class.java, MapKeySerializer { it.key })
            .addKeyDeserializer(
                Language::class.java,
                MapKeyDeserializer(Language::class.java, ::languageOf),
            )

    private fun languageOf(key: String): Language? = Language.entries.firstOrNull { it.key == key }

    private class KeySerializer<T : Any>(
        private val keyOf: (T) -> String,
    ) : ValueSerializer<T>() {
        override fun serialize(
            value: T,
            generator: JsonGenerator,
            context: SerializationContext,
        ) {
            generator.writeString(keyOf(value))
        }
    }

    private class MapKeySerializer<T : Any>(
        private val keyOf: (T) -> String,
    ) : ValueSerializer<T>() {
        override fun serialize(
            value: T,
            generator: JsonGenerator,
            context: SerializationContext,
        ) {
            generator.writeName(keyOf(value))
        }
    }

    private class MapKeyDeserializer<T : Any>(
        private val type: Class<T>,
        private val fromKey: (String) -> T?,
    ) : JacksonKeyDeserializer() {
        override fun deserializeKey(
            key: String,
            context: DeserializationContext,
        ): Any = fromKey(key) ?: context.handleWeirdKey(type, key, "not a known key")
    }

    private class KeyDeserializer<T : Any>(
        private val type: Class<T>,
        private val fromKey: (String) -> T?,
    ) : ValueDeserializer<T>() {
        override fun deserialize(
            parser: JsonParser,
            context: DeserializationContext,
        ): T {
            val key = parser.valueAsString
            return fromKey(key)
                ?: type.cast(context.handleWeirdStringValue(type, key, "not a known key"))
        }
    }
}
