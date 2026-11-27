package com.lumeserve.api.identity.internal.core.application.service

import java.time.Clock
import java.time.Instant
import java.time.LocalDate

class Links(private val clock: Clock) {
    fun bad(): List<Any> = listOf(Instant.now(), LocalDate.now(), System.currentTimeMillis(), Clock.systemUTC())

    fun good(): List<Any> = listOf(Instant.now(clock), LocalDate.now(clock), System.nanoTime())
}
