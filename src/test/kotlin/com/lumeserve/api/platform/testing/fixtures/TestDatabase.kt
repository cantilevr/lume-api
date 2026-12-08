package com.lumeserve.api.platform.testing.fixtures

import com.lumeserve.api.notification.testing.FakeEmailSender
import com.lumeserve.api.platform.testing.fixtures.module.TestModule
import org.springframework.boot.jdbc.autoconfigure.JdbcConnectionDetails
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.test.context.DynamicPropertyRegistrar
import org.testcontainers.postgresql.PostgreSQLContainer
import org.testcontainers.utility.MountableFile

@TestConfiguration(proxyBeanMethods = false)
@Import(TestModule::class, FakeEmailSender::class)
class TestDatabase {
    @Bean
    fun jdbcConnectionDetails(): JdbcConnectionDetails = TestPostgres.app

    @Bean
    fun flywayAsOwner() =
        DynamicPropertyRegistrar {
            it.add("spring.flyway.user") { TestPostgres.OWNER }
            it.add("spring.flyway.password") { TestPostgres.OWNER }
        }
}

object TestPostgres {
    const val OWNER = "lume_owner"
    const val APP = "lume_app"
    private const val MAX_CONNECTIONS = 500

    val container: PostgreSQLContainer by lazy {
        PostgreSQLContainer("postgres:18-alpine")
            .withDatabaseName("lume")
            .withCommand("postgres", "-c", "fsync=off", "-c", "max_connections=$MAX_CONNECTIONS")
            .withCopyFileToContainer(
                MountableFile.forClasspathResource("database/roles.sql"),
                "/docker-entrypoint-initdb.d/roles.sql",
            ).also { it.start() }
    }

    val app: JdbcConnectionDetails =
        object : JdbcConnectionDetails {
            override fun getUsername() = APP

            override fun getPassword() = APP

            override fun getJdbcUrl(): String = container.jdbcUrl
        }
}
