package com.lumeserve.api.platform.error

import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.time.Duration

class ToProblemTest {
    private val handler = ProblemHandler()

    @Test
    fun `Refused answers 422 with its code and params`() {
        val problem = handler.toProblem(Refused(TOO_LONG, mapOf("max" to 80)))

        problem.statusCode.value() shouldBe 422
        problem.property("code") shouldBe TOO_LONG
        problem.property("params") shouldBe mapOf("max" to 80)
    }

    @Test
    fun `Invalid answers 422 request invalid with an entry per field`() {
        val error = FieldError("name", ErrorCode(TOO_LONG), mapOf("max" to 80))

        val problem = handler.toProblem(Invalid(listOf(error)))

        problem.statusCode.value() shouldBe 422
        problem.property("code") shouldBe "request.invalid"
        problem.property("errors") shouldBe
            listOf(mapOf("field" to "name", "code" to TOO_LONG, "params" to mapOf("max" to 80)))
    }

    @Test
    fun `NotFound answers 404`() {
        handler.toProblem(NotFound("fixture.thing.not_found")).statusCode.value() shouldBe 404
    }

    @Test
    fun `NotAllowed answers 403`() {
        handler.toProblem(NotAllowed(SharedErrors.ACCESS_DENIED)).statusCode.value() shouldBe 403
    }

    @Test
    fun `Conflict answers 409, with Retry-After in whole seconds when it carries a time`() {
        val problem =
            handler.toProblem(
                Conflict(SharedErrors.COMMAND_IN_PROGRESS, retryAfter = Duration.ofMillis(1500)),
            )

        problem.statusCode.value() shouldBe 409
        problem.headers.getFirst("Retry-After") shouldBe "2"
    }

    @Test
    fun `Conflict without a time sends no Retry-After`() {
        handler
            .toProblem(
                Conflict(SharedErrors.CONFLICT_STALE),
            ).headers
            .getFirst("Retry-After")
            .shouldBeNull()
    }

    @Test
    fun `TryLater answers 429 with Retry-After`() {
        val problem = handler.toProblem(TryLater("fixture.link.too_soon", Duration.ofSeconds(60)))

        problem.statusCode.value() shouldBe 429
        problem.headers.getFirst("Retry-After") shouldBe "60"
    }

    @Test
    fun `TryLater for server unavailable answers 503 with Retry-After`() {
        val problem =
            handler.toProblem(
                TryLater(SharedErrors.SERVER_UNAVAILABLE, Duration.ofSeconds(5)),
            )

        problem.statusCode.value() shouldBe 503
        problem.headers.getFirst("Retry-After") shouldBe "5"
    }

    private fun Problem.property(name: String): Any? = body?.properties?.get(name)

    private companion object {
        const val TOO_LONG = "fixture.thing.too_long"
    }
}
