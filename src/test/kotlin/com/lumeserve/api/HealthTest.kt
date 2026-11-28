package com.lumeserve.api

import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.platform.web.Http
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.junit.jupiter.api.Test
import org.springframework.boot.test.web.server.LocalManagementPort
import org.springframework.test.context.TestPropertySource

@TestPropertySource(properties = ["management.server.port=0"])
class HealthTest(
    @LocalManagementPort managementPort: Int,
) : WebTest() {
    private val management = Http(managementPort)

    @Test
    fun `health answers UP on the public port, with nothing else`() {
        client
            .get()
            .uri("/health")
            .exchange()
            .expectStatus()
            .isOk
            .expectBody(String::class.java)
            .isEqualTo("""{"status":"UP"}""")
    }

    @Test
    fun `liveness answers on the management port`() {
        val response = management.get("/actuator/health/liveness")

        response.statusCode() shouldBe 200
        response.body() shouldContain "\"status\":\"UP\""
    }

    @Test
    fun `readiness answers on the management port`() {
        val response = management.get("/actuator/health/readiness")

        response.statusCode() shouldBe 200
        response.body() shouldContain "\"status\":\"UP\""
    }

    @Test
    fun `actuator is not on the public port`() {
        client
            .get()
            .uri("/actuator/health")
            .exchange()
            .expectStatus()
            .isNotFound
    }
}
