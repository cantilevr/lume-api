package com.lumeserve.api.platform.error

import com.lumeserve.api.platform.web.Http
import com.lumeserve.fixture.web.RefusingController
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

@SpringBootTest(webEnvironment = RANDOM_PORT)
@Import(RefusingController::class)
class ProblemHandlerTest(
    @LocalServerPort port: Int,
) {
    private val http = Http(port)
    private val json = JsonMapper.builder().build()

    @Test
    fun `Refused answers 422 with its code and params`() {
        val response = http.get("/fixture/refused")

        response.statusCode() shouldBe 422
        response.problem() shouldBe
            json.readTree(
                """{"title":"Unprocessable Content","status":422,
                "code":"fixture.thing.too_long","params":{"max":80}}""",
            )
    }

    @Test
    fun `Invalid answers 422 request invalid with an entry per field`() {
        val response = http.get("/fixture/invalid")

        response.statusCode() shouldBe 422
        response.problem()["code"].asString() shouldBe "request.invalid"
        response.problem()["errors"] shouldBe
            json.readTree(
                """[{"field":"name","code":"fixture.thing.too_long","params":{"max":80}}]""",
            )
    }

    @Test
    fun `NotFound answers 404`() {
        http.get("/fixture/not-found").shouldAnswer(404, "fixture.thing.not_found")
    }

    @Test
    fun `NotAllowed answers 403`() {
        http.get("/fixture/not-allowed").shouldAnswer(403, "access.denied")
    }

    @Test
    fun `Conflict answers 409, with Retry-After in whole seconds when it carries a time`() {
        val response = http.get("/fixture/conflict")

        response.shouldAnswer(409, "command.in_progress")
        response.headers().firstValue("Retry-After").orElse(null) shouldBe "2"
    }

    @Test
    fun `Conflict without a time sends no Retry-After`() {
        val response = http.get("/fixture/stale")

        response.shouldAnswer(409, "conflict.stale")
        response.headers().firstValue("Retry-After").isPresent shouldBe false
    }

    @Test
    fun `TryLater answers 429 with Retry-After`() {
        val response = http.get("/fixture/too-many")

        response.shouldAnswer(429, "fixture.link.too_soon")
        response.headers().firstValue("Retry-After").orElse(null) shouldBe "60"
    }

    @Test
    fun `TryLater for server unavailable answers 503 with Retry-After`() {
        val response = http.get("/fixture/unavailable")

        response.shouldAnswer(503, "server.unavailable")
        response.headers().firstValue("Retry-After").orElse(null) shouldBe "5"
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
    }
}
