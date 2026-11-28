package com.lumeserve.api.platform.persistence

import com.lumeserve.api.platform.testing.TestDatabase
import com.lumeserve.api.platform.testing.TestPostgres
import io.kotest.matchers.collections.shouldContainOnly
import io.kotest.matchers.shouldBe
import org.jooq.DSLContext
import org.jooq.impl.DSL
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import

@SpringBootTest
@Import(TestDatabase::class)
class DatabaseRolesTest(
    private val db: DSLContext,
) {
    @Test
    fun `requests and jobs run as lume_app`() {
        db.fetchValue("select current_user") shouldBe "lume_app"
    }

    @Test
    fun `Flyway migrates as lume_owner`() {
        val installers =
            asOwner { owner ->
                owner
                    .fetch("select distinct installed_by from platform.flyway_schema_history")
                    .map { it.get(0, String::class.java) }
            }

        installers shouldContainOnly listOf("lume_owner")
    }

    private fun <T> asOwner(block: (DSLContext) -> T): T =
        DSL
            .using(TestPostgres.container.jdbcUrl, TestPostgres.OWNER, TestPostgres.OWNER)
            .use(block)
}
