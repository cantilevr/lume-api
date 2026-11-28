package com.lumeserve.api.platform.web

import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Import
import tools.jackson.databind.SerializationFeature
import tools.jackson.databind.cfg.JsonNodeFeature
import tools.jackson.databind.json.JsonMapper
import java.io.File

@SpringBootTest(webEnvironment = RANDOM_PORT, properties = ["springdoc.api-docs.enabled=true"])
@Import(TestDatabase::class)
class OpenApiTest(
    @LocalServerPort port: Int,
) {
    private val http = Http(port)
    private val committed = File("openapi.json")
    private val json =
        JsonMapper
            .builder()
            .enable(SerializationFeature.INDENT_OUTPUT)
            .enable(JsonNodeFeature.WRITE_PROPERTIES_SORTED)
            .build()

    @Test
    fun `the committed openapi json is the one the code generates`() {
        val generated =
            json.writeValueAsString(json.readTree(http.get("/v3/api-docs").body())) + "\n"

        if (System.getProperty("lume.openapi.write") == "true") committed.writeText(generated)

        withClue("openapi.json is out of date: run ./gradlew test -PwriteOpenApi") {
            committed.takeIf { it.exists() }?.readText() shouldBe generated
        }
    }
}
