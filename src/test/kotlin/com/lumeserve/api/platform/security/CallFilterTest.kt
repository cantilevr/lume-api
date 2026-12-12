package com.lumeserve.api.platform.security

import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.platform.testing.fixtures.CallController
import com.lumeserve.api.platform.testing.fixtures.CallSeen
import com.lumeserve.api.platform.testing.fixtures.module.TestJobs
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.expectBody
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

@Import(CallController::class)
class CallFilterTest(
    client: RestTestClient,
    private val clock: Clock,
) : WebTest(client) {
    @Test
    fun `a request with no credentials is the anonymous actor's, happening now`() {
        // given
        val before = clock.instant()

        // when
        val call = callSeen()

        // then
        call.actor shouldBe AnonymousActor.toString()
        call.commandId.shouldBeNull()
        Instant.parse(call.occurredAt).isBefore(before) shouldBe false
    }

    @Test
    fun `a request is never a job's, whatever it sends`() {
        // when
        val call = callSeen("Lume-Job" to TestJobs.SENDS_PRODUCT, "Job" to TestJobs.SENDS_PRODUCT)

        // then
        call.job.shouldBeNull()
    }

    @Test
    fun `the idempotency key becomes the command id`() {
        // given
        val key = UUID.randomUUID().toString()

        // when
        val call = callSeen(IDEMPOTENCY_KEY to key)

        // then
        call.commandId shouldBe key
    }

    @Test
    fun `a key that isn't a UUID is refused with request idempotency_key invalid`() {
        refused(IDEMPOTENCY_KEY to "not-a-uuid", "request.idempotency_key.invalid")
        refused(IDEMPOTENCY_KEY to "1-1-1-1-1", "request.idempotency_key.invalid")
    }

    @Test
    fun `Lume-Occurred-At becomes the moment`() {
        // given
        val sent = clock.instant().minus(Duration.ofHours(3)).truncatedTo(ChronoUnit.SECONDS)

        // when
        val call = callSeen(OCCURRED_AT to sent.toString())

        // then
        call.occurredAt shouldBe sent.toString()
    }

    @Test
    fun `a sent moment is kept to the microsecond`() {
        // given
        val sent = clock.instant().minus(Duration.ofHours(3)).plusNanos(999)

        // when
        val call = callSeen(OCCURRED_AT to sent.toString())

        // then
        call.occurredAt shouldBe sent.truncatedTo(ChronoUnit.MICROS).toString()
    }

    @Test
    fun `a moment in the future is refused with command occurred_at invalid`() {
        val sent = clock.instant().plus(Duration.ofMinutes(1))

        refused(OCCURRED_AT to sent.toString(), "command.occurred_at.invalid")
    }

    @Test
    fun `a moment over 7 days old is refused with command occurred_at invalid`() {
        val sent = clock.instant().minus(Duration.ofDays(7).plusMinutes(1))

        refused(OCCURRED_AT to sent.toString(), "command.occurred_at.invalid")
    }

    @Test
    fun `a moment that can't be read is refused with command occurred_at invalid`() {
        refused(OCCURRED_AT to "yesterday", "command.occurred_at.invalid")
    }

    private fun callSeen(vararg headers: Pair<String, String>): CallSeen =
        checkNotNull(
            client
                .get()
                .uri("/fixture/call")
                .headers { h -> headers.forEach { (name, value) -> h.set(name, value) } }
                .exchange()
                .expectStatus()
                .isOk
                .expectBody<CallSeen>()
                .returnResult()
                .responseBody,
        )

    private fun refused(
        header: Pair<String, String>,
        code: String,
    ) {
        client
            .get()
            .uri("/fixture/call")
            .header(header.first, header.second)
            .exchange()
            .expectStatus()
            .isBadRequest
            .expectHeader()
            .contentType("application/problem+json")
            .expectBody()
            .jsonPath("$.status")
            .isEqualTo(400)
            .jsonPath("$.code")
            .isEqualTo(code)
            .jsonPath("$.instance")
            .isEqualTo("/fixture/call")
    }

    private companion object {
        const val IDEMPOTENCY_KEY = "Idempotency-Key"
        const val OCCURRED_AT = "Lume-Occurred-At"
    }
}
