package com.lumeserve.api.platform.observability

import com.lumeserve.api.shared.AccountId
import io.micrometer.observation.Observation
import io.micrometer.observation.ObservationRegistry
import org.springframework.stereotype.Component
import java.util.function.Supplier

@Component
class UseCaseObservations(
    private val registry: ObservationRegistry,
) {
    fun <R> around(
        useCase: String,
        account: AccountId?,
        work: () -> R,
    ): R =
        Observation
            .createNotStarted(NAME, registry)
            .contextualName(useCase)
            .lowCardinalityKeyValue(USE_CASE_TAG, useCase)
            .observe(
                Supplier {
                    LogContext.with(
                        mapOf(LogField.USE_CASE to useCase, LogField.ACCOUNT_ID to account),
                        work,
                    )
                },
            )

    private companion object {
        const val NAME = "lume.use_case"
        const val USE_CASE_TAG = "use_case"
    }
}
