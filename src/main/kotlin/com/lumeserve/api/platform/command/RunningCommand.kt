package com.lumeserve.api.platform.command

data class RunningCommand(
    val id: CommandId,
    val name: String,
    val claimed: Boolean,
) {
    fun <R> around(work: () -> R): R = ScopedValue.where(bound, this).call<R, Throwable>(work)

    companion object {
        private val bound: ScopedValue<RunningCommand> = ScopedValue.newInstance()

        fun current(): RunningCommand? = if (bound.isBound) bound.get() else null
    }
}
