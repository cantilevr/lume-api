package com.lumeserve.api.platform.persistence

import com.lumeserve.api.platform.testing.TestDatabase
import io.kotest.matchers.collections.shouldBeEmpty
import org.jooq.DSLContext
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import

@SpringBootTest
@Import(TestDatabase::class)
class TenancyRulesTest(
    private val db: DSLContext,
) {
    private val withoutPolicy = emptySet<String>()
    private val belongingToNoAccount = emptySet<String>()

    @Test
    fun `every table with account_id has a policy and never an empty account_id`() {
        val unguarded =
            names(
                """
                select n.nspname || '.' || c.relname
                from pg_class c
                    join pg_namespace n on n.oid = c.relnamespace
                    join pg_attribute a on a.attrelid = c.oid and a.attname = 'account_id'
                where $OURS and c.relkind in ('r', 'p')
                    and (not c.relrowsecurity
                        or not a.attnotnull
                        or not exists (select from pg_policy p where p.polrelid = c.oid))
                """,
            )

        (unguarded - withoutPolicy).shouldBeEmpty()
    }

    @Test
    fun `every table without account_id is on the list of tables that belong to no account`() {
        val unlisted =
            names(
                """
                select n.nspname || '.' || c.relname
                from pg_class c
                    join pg_namespace n on n.oid = c.relnamespace
                where $OURS and c.relkind in ('r', 'p')
                    and c.relname <> 'flyway_schema_history'
                    and not exists (
                        select from pg_attribute a
                        where a.attrelid = c.oid and a.attname = 'account_id'
                    )
                """,
            )

        (unlisted - belongingToNoAccount).shouldBeEmpty()
    }

    @Test
    fun `every view runs with its caller's rights`() {
        names(
            """
            select n.nspname || '.' || c.relname
            from pg_class c
                join pg_namespace n on n.oid = c.relnamespace
            where $OURS and c.relkind = 'v'
                and not coalesce('security_invoker=true' = any(c.reloptions), false)
            """,
        ).shouldBeEmpty()
    }

    @Test
    fun `no function runs with its owner's rights`() {
        names(
            """
            select n.nspname || '.' || p.proname
            from pg_proc p
                join pg_namespace n on n.oid = p.pronamespace
            where $OURS and p.prosecdef
            """,
        ).shouldBeEmpty()
    }

    private fun names(sql: String): Set<String> =
        db.fetch(sql.trimIndent()).map { it.get(0, String::class.java) }.toSet()

    private companion object {
        const val OURS =
            "n.nspname not like 'pg\\_%' and n.nspname not in ('information_schema', 'public')"
    }
}
