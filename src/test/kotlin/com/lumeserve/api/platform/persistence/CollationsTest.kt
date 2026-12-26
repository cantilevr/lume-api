package com.lumeserve.api.platform.persistence

import com.lumeserve.api.platform.testing.IntegrationTest
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import org.jooq.DSLContext
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import

@IntegrationTest
@SpringBootTest
@Import(TestDatabase::class)
class CollationsTest(
    private val db: DSLContext,
) {
    @Test
    fun `every collation of ours is neutral, in no market's locale`() {
        db
            .fetch(
                """
                select n.nspname || '.' || c.collname || ' ' || c.colllocale
                from pg_collation c
                    join pg_namespace n on n.oid = c.collnamespace
                where n.nspname not in ('pg_catalog', 'information_schema')
                """,
            ).map { it.get(0, String::class.java) }
            .shouldContainExactlyInAnyOrder(
                "account.primary und-u-ks-level1",
                "cellar.primary und-u-ks-level1",
            )
    }
}
