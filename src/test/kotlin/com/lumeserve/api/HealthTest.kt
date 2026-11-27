package com.lumeserve.api

import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT
import org.springframework.boot.test.web.server.LocalManagementPort
import org.springframework.boot.test.web.server.LocalServerPort
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse

@SpringBootTest(webEnvironment = RANDOM_PORT, properties = ["management.server.port=0"])
class HealthTest(
    @LocalServerPort private val port: Int,
    @LocalManagementPort private val managementPort: Int,
) {
    private val client = HttpClient.newHttpClient()

    @Test
    fun `health answers UP on the public port, with nothing else`() {
        val response = get(port, "/health")

        response.statusCode() shouldBe 200
        response.body() shouldBe """{"status":"UP"}"""
    }

    @Test
    fun `liveness answers on the management port`() {
        val response = get(managementPort, "/actuator/health/liveness")

        response.statusCode() shouldBe 200
        response.body() shouldContain "\"status\":\"UP\""
    }

    @Test
    fun `readiness answers on the management port`() {
        val response = get(managementPort, "/actuator/health/readiness")

        response.statusCode() shouldBe 200
        response.body() shouldContain "\"status\":\"UP\""
    }

    @Test
    fun `actuator is not on the public port`() {
        get(port, "/actuator/health").statusCode() shouldBe 404
    }

    private fun get(
        port: Int,
        path: String,
    ): HttpResponse<String> =
        client.send(
            HttpRequest.newBuilder(URI("http://localhost:$port$path")).GET().build(),
            HttpResponse.BodyHandlers.ofString(),
        )
}
