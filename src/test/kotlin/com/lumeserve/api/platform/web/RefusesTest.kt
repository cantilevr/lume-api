package com.lumeserve.api.platform.web

import com.lumeserve.api.platform.error.SharedErrors
import com.lumeserve.fixture.web.RefusingController
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Import
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper

@SpringBootTest(webEnvironment = RANDOM_PORT, properties = ["springdoc.api-docs.enabled=true"])
@Import(RefusingController::class)
class RefusesTest(
    @LocalServerPort port: Int,
) {
    private val spec = JsonMapper.builder().build().readTree(Http(port).get("/v3/api-docs").body())

    @Test
    fun `an endpoint's error response lists its own codes, then the machinery's`() {
        val expected = listOf(RefusingController.THING_TOO_LONG) + SharedErrors.all

        codesOf("/fixture/refused") shouldBe expected
    }

    @Test
    fun `an endpoint without Refuses lists the machinery's codes`() {
        codesOf("/fixture/boom") shouldBe SharedErrors.all
    }

    @Test
    fun `the error response is a problem`() {
        val schema = refusalSchemaOf("/fixture/refused")

        schema["allOf"][0]["\$ref"].asString() shouldBe "#/components/schemas/Problem"
        spec["components"]["schemas"].has("Problem") shouldBe true
        spec["components"]["schemas"].has("FieldError") shouldBe true
    }

    private fun codesOf(path: String): List<String> =
        refusalSchemaOf(path)["allOf"][1]["properties"]["code"]["enum"]
            .toList()
            .map { it.asString() }

    private fun refusalSchemaOf(path: String): JsonNode =
        spec["paths"][path]["get"]["responses"]["default"]["content"][PROBLEM_JSON]["schema"]

    private companion object {
        const val PROBLEM_JSON = "application/problem+json"
    }
}
