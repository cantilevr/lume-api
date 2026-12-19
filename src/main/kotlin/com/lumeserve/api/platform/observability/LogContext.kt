package com.lumeserve.api.platform.observability

import com.lumeserve.api.platform.security.Actor
import com.lumeserve.api.platform.security.AdminActor
import com.lumeserve.api.platform.security.AgentActor
import com.lumeserve.api.platform.security.AnonymousActor
import com.lumeserve.api.platform.security.PersonActor
import com.lumeserve.api.platform.security.SystemActor
import org.slf4j.MDC

object LogContext {
    fun <T> with(
        fields: Map<LogField, Any?>,
        block: () -> T,
    ): T {
        val before = MDC.getCopyOfContextMap()
        fields.forEach { (field, value) -> value?.let { put(field, it) } }
        try {
            return block()
        } finally {
            if (before == null) MDC.clear() else MDC.setContextMap(before)
        }
    }

    fun put(
        field: LogField,
        value: Any,
    ) {
        MDC.put(field.key, textOf(value))
    }

    private fun textOf(value: Any): String = if (value is Actor) nameOf(value) else value.toString()

    private fun nameOf(actor: Actor): String =
        when (actor) {
            is PersonActor -> actor.person.toString()
            is AgentActor -> "agent:${actor.connection.value}"
            AdminActor -> "admin"
            SystemActor -> "system"
            AnonymousActor -> "anonymous"
        }
}
