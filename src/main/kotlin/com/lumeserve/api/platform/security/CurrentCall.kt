package com.lumeserve.api.platform.security

import com.lumeserve.api.platform.command.CommandId
import java.time.Instant

data class CurrentCall(
    val actor: Actor,
    val commandId: CommandId?,
    val occurredAt: Instant,
    val causedBy: Actor? = null,
    val causedByCommand: CommandId? = null,
    val job: String? = null,
) {
    fun <R> around(work: () -> R): R = ScopedValue.where(bound, this).call<R, Throwable>(work)

    companion object {
        private val bound: ScopedValue<CurrentCall> = ScopedValue.newInstance()

        fun get(): CurrentCall {
            check(
                bound.isBound,
            ) { "No call is bound: the work runs outside a request, listener or job" }
            return bound.get()
        }
    }
}
