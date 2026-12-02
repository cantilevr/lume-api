package com.lumeserve.api.notification.internal.adapter.resend

import com.lumeserve.api.notification.internal.core.application.port.EmailSender
import com.lumeserve.api.notification.internal.core.domain.OutgoingEmail
import com.lumeserve.api.platform.observability.OutsideCall
import com.lumeserve.api.platform.observability.OutsideCalls
import com.lumeserve.api.platform.observability.OutsideCalls.Outcome
import org.springframework.http.ResponseEntity
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientResponseException
import org.springframework.web.client.toEntity
import java.time.Duration

class ResendEmailSender(
    private val client: RestClient,
    private val from: String,
    private val outsideCalls: OutsideCalls,
) : EmailSender {
    override fun send(email: OutgoingEmail) {
        val started = System.nanoTime()
        val result = runCatching { post(email) }
        record(result, Duration.ofNanos(System.nanoTime() - started))
        result.getOrThrow()
    }

    private fun post(email: OutgoingEmail): ResponseEntity<Sent> =
        client
            .post()
            .uri("/emails")
            .header(IDEMPOTENCY_KEY, email.idempotencyKey())
            .body(ResendEmail.of(from, email))
            .retrieve()
            .toEntity<Sent>()

    private fun record(
        result: Result<ResponseEntity<Sent>>,
        elapsed: Duration,
    ) {
        val answer = result.getOrNull()
        val status =
            answer?.statusCode?.value()
                ?: (result.exceptionOrNull() as? RestClientResponseException)?.statusCode?.value()
        outsideCalls.record(
            OutsideCall(
                SERVICE,
                OPERATION,
                if (result.isSuccess) Outcome.DONE else Outcome.FAILED,
                status,
                elapsed,
                answer?.body?.id,
            ),
        )
    }

    data class Sent(
        val id: String,
    )

    private companion object {
        const val SERVICE = "resend"
        const val OPERATION = "send_email"
        const val IDEMPOTENCY_KEY = "Idempotency-Key"
    }
}
