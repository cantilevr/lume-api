package com.lumeserve.api.platform.web

import com.lumeserve.api.platform.testing.IntegrationTest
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

@IntegrationTest
@SpringBootTest(webEnvironment = RANDOM_PORT, properties = ["springdoc.api-docs.enabled=true"])
@Import(TestDatabase::class)
class OpenApiTest(
    @LocalServerPort port: Int,
) {
    private val http = Http(port)
    private val json =
        JsonMapper
            .builder()
            .enable(SerializationFeature.INDENT_OUTPUT)
            .enable(JsonNodeFeature.WRITE_PROPERTIES_SORTED)
            .build()

    @Test
    fun `the committed openapi json is the public group the code generates`() {
        checkCommitted(SpecGroups.PUBLIC, File("openapi.json"))
    }

    @Test
    fun `the committed openapi-admin json is the admin group the code generates`() {
        checkCommitted(SpecGroups.ADMIN, File("openapi-admin.json"))
    }

    private fun checkCommitted(
        group: String,
        committed: File,
    ) {
        val generated =
            json.writeValueAsString(json.readTree(http.get("/v3/api-docs/$group").body())) + "\n"

        if (System.getProperty("lume.openapi.write") == "true") committed.writeText(generated)

        withClue("${committed.name} is out of date: run ./gradlew integrationTest -PwriteOpenApi") {
            committed.takeIf { it.exists() }?.readText() shouldBe generated
        }
    }
}
