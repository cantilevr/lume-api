package com.lumeserve.api.platform.jobs

import org.slf4j.LoggerFactory
import org.springframework.util.ErrorHandler
import java.util.Collections
import java.util.WeakHashMap

object LoggedFailures : ErrorHandler {
    private val log = LoggerFactory.getLogger(LoggedFailures::class.java)
    private val logged: MutableSet<Throwable> =
        Collections.synchronizedSet(
            Collections.newSetFromMap(WeakHashMap()),
        )

    fun remember(failure: Throwable) {
        logged += failure
    }

    override fun handleError(failure: Throwable) {
        if (!logged.remove(failure)) log.error("A scheduled task failed", failure)
    }
}
