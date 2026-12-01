package com.lumeserve.api.platform.observability

import com.lumeserve.api.platform.error.Refusal
import com.lumeserve.api.shared.AccountId
import io.micrometer.observation.Observation
import io.micrometer.observation.ObservationRegistry
import org.springframework.stereotype.Component

@Component
class UseCaseObservations(
    private val registry: ObservationRegistry,
) {
    fun <R> around(
        useCase: String,
        account: AccountId?,
        work: () -> R,
    ): R {
        val observation =
            Observation
                .createNotStarted(NAME, registry)
                .contextualName(useCase)
                .lowCardinalityKeyValue(USE_CASE_TAG, useCase)
                .start()
        var outcome = FAILED
        return try {
            runCatching {
                observation.openScope().use {
                    LogContext.with(
                        mapOf(LogField.USE_CASE to useCase, LogField.ACCOUNT_ID to account),
                        work,
                    )
                }
            }.onSuccess { outcome = DONE }
                .onFailure {
                    if (it is Refusal) outcome = REFUSED
                    observation.error(it)
                }.getOrThrow()
        } finally {
            observation.lowCardinalityKeyValue(OUTCOME_TAG, outcome).stop()
        }
    }

    companion object {
        const val NAME = "lume.use_case"
        private const val USE_CASE_TAG = "use_case"
        private const val OUTCOME_TAG = "outcome"
        private const val DONE = "done"
        private const val REFUSED = "refused"
        private const val FAILED = "failed"
    }
}
