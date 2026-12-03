package com.lumeserve.api.platform.web

sealed interface Change<out T> {
    data object Keep : Change<Nothing>

    data class Set<out T>(
        val value: T,
    ) : Change<T>

    data object Clear : Change<Nothing?>
}

@Suppress("UNCHECKED_CAST")
fun <T> Change<T>.or(current: T): T =
    when (this) {
        Change.Keep -> current
        is Change.Set -> value
        Change.Clear -> null as T
    }
