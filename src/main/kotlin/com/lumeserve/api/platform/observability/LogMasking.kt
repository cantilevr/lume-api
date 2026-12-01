package com.lumeserve.api.platform.observability

import ch.qos.logback.classic.spi.ILoggingEvent
import org.springframework.boot.json.JsonWriter
import org.springframework.boot.logging.structured.StructuredLoggingJsonMembersCustomizer

class LogMasking : StructuredLoggingJsonMembersCustomizer<ILoggingEvent> {
    override fun customize(members: JsonWriter.Members<ILoggingEvent>) {
        members.applyingValueProcessor(
            JsonWriter.ValueProcessor
                .of(String::class.java) { it?.let(PersonalDataMask::mask) }
                .whenHasPath { it.toString() in MASKED },
        )
    }

    private companion object {
        val MASKED = setOf("message", "stack_trace")
    }
}
