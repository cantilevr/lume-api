package com.lumeserve.api

import com.lumeserve.api.platform.testing.WebTest
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.jdbc.datasource.DriverManagerDataSource
import javax.sql.DataSource

@Import(HealthWithoutDatabaseTest.UnreachableDatabase::class)
class HealthWithoutDatabaseTest : WebTest() {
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

    @TestConfiguration(proxyBeanMethods = false)
    class UnreachableDatabase {
        @Bean
        fun dataSource(): DataSource = DriverManagerDataSource("jdbc:postgresql://localhost:1/lume")
    }
}
