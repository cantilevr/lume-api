package com.lumeserve.api.platform.command

import java.util.concurrent.atomic.AtomicBoolean

data class RunningCommand(
    val entry: LogEntry,
    val run: RunId?,
) {
    private val wrote = AtomicBoolean()

    val id: CommandId get() = entry.id

    fun firstWrite(): Boolean = wrote.compareAndSet(false, true)

    fun <R> around(work: () -> R): R = ScopedValue.where(bound, this).call<R, Throwable>(work)

    companion object {
        private val bound: ScopedValue<RunningCommand> = ScopedValue.newInstance()

        fun current(): RunningCommand? = if (bound.isBound) bound.get() else null
    }
}
