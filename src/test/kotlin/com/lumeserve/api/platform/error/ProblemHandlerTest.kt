package com.lumeserve.api.platform.error

import com.lumeserve.api.platform.testing.IntegrationTest
import com.lumeserve.api.platform.testing.fixtures.WebFixtures
import com.lumeserve.api.platform.web.Http
import com.lumeserve.api.shared.InvalidValue
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Import
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.net.http.HttpResponse
import java.time.Duration

@IntegrationTest
@SpringBootTest(webEnvironment = RANDOM_PORT)
@Import(WebFixtures::class)
class ProblemHandlerTest(
    @LocalServerPort port: Int,
) {
    private val http = Http(port)
    private val json = JsonMapper.builder().build()
    private val handler = ProblemHandler()

    @Test
    fun `Refused answers 422 with its code and params`() {
        val problem = handler.refusal(Refused(TOO_LONG, mapOf("max" to 80)))

        problem.statusCode.value() shouldBe 422
        problem.property("code") shouldBe TOO_LONG
        problem.property("params") shouldBe mapOf("max" to 80)
    }

    @Test
    fun `a shared value's refusal answers 422 with its code and params`() {
        val problem = handler.invalidValue(InvalidValue("email.too_long", mapOf("max" to 254)))

        problem.statusCode.value() shouldBe 422
        problem.property("code") shouldBe "email.too_long"
        problem.property("params") shouldBe mapOf("max" to 254)
    }

    @Test
    fun `Invalid answers 422 request invalid with an entry per field`() {
        val error = FieldError("name", ErrorCode(TOO_LONG), mapOf("max" to 80))

        val problem = handler.refusal(Invalid(listOf(error)))

        problem.statusCode.value() shouldBe 422
        problem.property("code") shouldBe "request.invalid"
        problem.property("errors") shouldBe
            listOf(mapOf("field" to "name", "code" to TOO_LONG, "params" to mapOf("max" to 80)))
    }

    @Test
    fun `Malformed answers 400 with its code`() {
        val problem = handler.refusal(Malformed(PlatformErrors.IDEMPOTENCY_KEY_MISSING))

        problem.statusCode.value() shouldBe 400
        problem.property("code") shouldBe "request.idempotency_key.missing"
        problem.property("errors") shouldBe null
    }

    @Test
    fun `Malformed answers 400 with an entry per field, when it has them`() {
        val error = FieldError("ids[1]", ErrorCode(PlatformErrors.REQUEST_FIELD_MALFORMED))

        val problem =
            handler.refusal(Malformed(PlatformErrors.REQUEST_MALFORMED, errors = listOf(error)))

        problem.statusCode.value() shouldBe 400
        problem.property("code") shouldBe "request.malformed"
        problem.property("errors") shouldBe
            listOf(
                mapOf(
                    "field" to "ids[1]",
                    "code" to "request.field.malformed",
                    "params" to emptyMap<String, Any?>(),
                ),
            )
    }

    @Test
    fun `NotFound answers 404`() {
        handler.refusal(NotFound("fixture.thing.not_found")).statusCode.value() shouldBe 404
    }

    @Test
    fun `Unauthenticated answers 401, with its code`() {
        val problem = handler.refusal(Unauthenticated("fixture.link.invalid"))

        problem.statusCode.value() shouldBe 401
        problem.property("code") shouldBe "fixture.link.invalid"
    }

    @Test
    fun `NotAllowed answers 403`() {
        handler.refusal(NotAllowed(PlatformErrors.ACCESS_DENIED)).statusCode.value() shouldBe 403
    }

    @Test
    fun `Conflict answers 409, without Retry-After`() {
        val problem = handler.refusal(Conflict(PlatformErrors.COMMAND_IN_PROGRESS))

        problem.statusCode.value() shouldBe 409
        problem.headers.getFirst("Retry-After").shouldBeNull()
    }

    @Test
    fun `Unavailable answers 503 server unavailable, without Retry-After`() {
        val problem = handler.refusal(Unavailable("server.unavailable"))

        problem.statusCode.value() shouldBe 503
        problem.body?.properties?.get("code") shouldBe "server.unavailable"
        problem.headers.getFirst("Retry-After").shouldBeNull()
    }

    @Test
    fun `TryLater answers 429, with Retry-After in whole seconds`() {
        val problem = handler.refusal(TryLater("fixture.link.too_soon", Duration.ofMillis(59_500)))

        problem.statusCode.value() shouldBe 429
        problem.headers.getFirst("Retry-After") shouldBe "60"
    }

    @Test
    fun `anything else answers 500 server error, with no detail`() {
        val response = http.get("/fixture/boom")

        response.shouldAnswer(500, "server.error")
        response.body() shouldNotContain "secret"
    }

    @Test
    fun `a body that isn't JSON answers 400 request malformed`() {
        val response = http.post("/fixture/things", "{not json")

        response.shouldAnswer(400, "request.malformed")
        response.problem().has("errors") shouldBe false
    }

    @Test
    fun `a value of the wrong type answers 400 with the field at fault`() {
        val response = http.post("/fixture/things", thing(count = "\"many\""))

        response.shouldAnswer(400, "request.malformed")
        response.problem()["errors"] shouldBe
            json.readTree("""[{"field":"count","code":"request.field.malformed","params":{}}]""")
    }

    @Test
    fun `a missing field answers 400 with the field at fault`() {
        val response = http.post("/fixture/things", """{"id":"$ID","displayName":null,"count":1}""")

        response.shouldAnswer(400, "request.malformed")
        response.problem()["errors"][0]["field"].asString() shouldBe "madeAt"
    }

    @Test
    fun `a path value of the wrong type answers 400 with the field at fault`() {
        val response = http.get("/fixture/things/not-a-uuid")

        response.shouldAnswer(400, "request.malformed")
        response.problem()["errors"][0]["field"].asString() shouldBe "id"
    }

    @Test
    fun `a blank path value answers 400 with the field at fault`() {
        val response = http.get("/fixture/things/%20")

        response.shouldAnswer(400, "request.malformed")
        response.problem()["errors"][0]["field"].asString() shouldBe "id"
    }

    @Test
    fun `a query value of the wrong type in a query object answers 400 with the field`() {
        val response = http.get("/fixture/ranges?from=soon")

        response.shouldAnswer(400, "request.malformed")
        response.problem()["errors"][0]["field"].asString() shouldBe "from"
    }

    @Test
    fun `a required query value left out answers 400 with the field at fault`() {
        val response = http.get("/fixture/counts")

        response.shouldAnswer(400, "request.malformed")
        response.problem()["errors"][0]["field"].asString() shouldBe "count"
    }

    @Test
    fun `an unknown field answers 422 request invalid on that field`() {
        val response = http.post("/fixture/things", thing(extra = ""","nmae":"typo""""))

        response.shouldAnswer(422, "request.invalid")
        response.problem()["errors"] shouldBe
            json.readTree("""[{"field":"nmae","code":"request.field.unknown","params":{}}]""")
    }

    @Test
    fun `an unknown path answers 404 request route_unknown`() {
        http.get("/no/such/path").shouldAnswer(404, "request.route_unknown")
    }

    @Test
    fun `a path without that method answers 405 with Allow`() {
        val response = http.delete("/fixture/things")

        response.shouldAnswer(405, "request.method_not_allowed")
        response.headers().firstValue("Allow").orElse(null) shouldBe "POST"
    }

    @Test
    fun `a body that isn't JSON by its type answers 415`() {
        http
            .post(
                "/fixture/things",
                "hello",
                type = "text/plain",
            ).shouldAnswer(415, "request.unsupported_type")
    }

    private fun Problem.property(name: String): Any? = body?.properties?.get(name)

    private fun HttpResponse<String>.problem(): JsonNode = json.readTree(body())

    private fun HttpResponse<String>.shouldAnswer(
        status: Int,
        code: String,
    ) {
        statusCode() shouldBe status
        headers().firstValue("Content-Type").orElse(null) shouldBe "application/problem+json"
        problem()["status"].asInt() shouldBe status
        problem()["code"].asString() shouldBe code
    }

    private fun thing(
        count: String = "1",
        extra: String = "",
    ) = """{"id":"$ID","madeAt":"2026-11-25T14:03:00Z","displayName":null,"count":$count$extra}"""

    private companion object {
        const val ID = "0193a1b2-c3d4-7e5f-8a9b-0c1d2e3f4a5b"
        const val TOO_LONG = "fixture.thing.too_long"
    }
}
