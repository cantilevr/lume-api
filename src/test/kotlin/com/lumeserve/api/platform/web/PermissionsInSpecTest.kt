package com.lumeserve.api.platform.web

import com.lumeserve.api.platform.testing.fixtures.CallController
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import com.lumeserve.api.platform.testing.fixtures.module.TestUseCases
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Import
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper

@SpringBootTest(webEnvironment = RANDOM_PORT, properties = ["springdoc.api-docs.enabled=true"])
@Import(TestDatabase::class, TestUseCases::class, CallController::class)
class PermissionsInSpecTest(
    @LocalServerPort port: Int,
) {
    private val json = JsonMapper.builder().build()
    private val spec: JsonNode by lazy { json.readTree(Http(port).get("/v3/api-docs").body()) }

    @Test
    fun `an operation's security scope is the permission of the use case it sends to`() {
        // given
        val operation = spec["paths"]["/fixture/accounts/{accountId}/widgets"]["post"]

        // when
        val security = operation["security"]

        // then
        security.toString() shouldBe """[{"session":["account:widgets:add"]}]"""
    }

    @Test
    fun `every permission is a value of the Permission schema`() {
        // given
        val schema = spec["components"]["schemas"]["Permission"]

        // when
        val values = schema["enum"]

        // then
        values shouldBe
            json.readTree(
                """["account:widgets:add","account:widgets:count-all","account:widgets:read","cellar:wines:add"]""",
            )
    }

    @Test
    fun `the session is a security scheme, the lume_session cookie`() {
        // given
        val schemes = spec["components"]["securitySchemes"]

        // when
        val session = schemes["session"]

        // then
        session shouldBe json.readTree("""{"in":"cookie","name":"lume_session","type":"apiKey"}""")
    }
}
