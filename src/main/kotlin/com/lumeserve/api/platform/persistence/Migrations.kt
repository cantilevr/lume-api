package com.lumeserve.api.platform.persistence

import org.flywaydb.core.Flyway
import org.springframework.beans.factory.InitializingBean
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.jdbc.autoconfigure.JdbcConnectionDetails
import org.springframework.stereotype.Component

@Component
class Migrations(
    private val connection: JdbcConnectionDetails,
    @param:Value("\${spring.flyway.user}") private val user: String,
    @param:Value("\${spring.flyway.password}") private val password: String,
) : InitializingBean {
    override fun afterPropertiesSet() {
        migrate(Schema.platform)
        Schema.ofModules().forEach(::migrate)
    }

    fun migrate(schema: Schema) {
        Flyway
            .configure()
            .dataSource(connection.jdbcUrl, user, password)
            .schemas(schema.name)
            .locations("classpath:${schema.location}", "classpath:$CALLBACKS")
            .load()
            .migrate()
    }

    private companion object {
        const val CALLBACKS = "com/lumeserve/api/platform/persistence/callback"
    }
}
