package com.lumeserve.api

import com.lumeserve.api.platform.testing.IntegrationTest
import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.platform.web.Http
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.test.web.server.LocalManagementPort
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.jdbc.datasource.DriverManagerDataSource
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.client.RestTestClient
import javax.sql.DataSource

@IntegrationTest
class HealthTest {
    @Nested
    @TestPropertySource(properties = ["management.server.port=0"])
    inner class WithTheDatabase(
        client: RestTestClient,
        @LocalManagementPort managementPort: Int,
    ) : WebTest(client) {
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

    @Nested
    @Import(UnreachableDatabase::class)
    @TestPropertySource(properties = ["management.server.port=0"])
    inner class WithoutTheDatabase(
        client: RestTestClient,
        @LocalManagementPort managementPort: Int,
    ) : WebTest(client) {
        private val management = Http(managementPort)

        @Test
        fun `readiness answers DOWN when the database can't be reached`() {
            // when
            val response = management.get("/actuator/health/readiness")

            // then
            response.statusCode() shouldBe 503
            response.body() shouldContain "\"status\":\"DOWN\""
        }

        @Test
        fun `health answers DOWN when the database can't be reached`() {
            client
                .get()
                .uri("/health")
                .exchange()
                .expectStatus()
                .isEqualTo(503)
                .expectBody(String::class.java)
                .isEqualTo("""{"status":"DOWN"}""")
        }
    }
}

@TestConfiguration(proxyBeanMethods = false)
class UnreachableDatabase {
    @Bean
    fun dataSource(): DataSource = DriverManagerDataSource("jdbc:postgresql://localhost:1/lume")
}
