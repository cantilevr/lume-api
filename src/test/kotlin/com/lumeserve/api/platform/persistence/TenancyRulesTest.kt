package com.lumeserve.api.platform.persistence

import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import org.jooq.DSLContext
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import

@SpringBootTest
@Import(TestDatabase::class)
class TenancyRulesTest(
    private val db: DSLContext,
) {
    private val belongingToNoAccount = setOf("platform.shedlock")
    private val withAccountButNoPolicy = setOf("platform.command_claim")

    @Test
    fun `every table with account_id has in_account and never an empty account_id`() {
        names(
            """
            select n.nspname || '.' || c.relname
            from pg_class c
                join pg_namespace n on n.oid = c.relnamespace
                join pg_attribute a on a.attrelid = c.oid and a.attname = 'account_id'
            where $OURS and c.relkind in ('r', 'p')
                and n.nspname || '.' || c.relname <> all(?)
                and (not c.relrowsecurity
                    or not a.attnotnull
                    or not exists (
                        select from pg_policy p
                        where p.polrelid = c.oid and p.polname = 'in_account'
                            and p.polcmd = '*' and p.polpermissive
                            and pg_get_expr(p.polqual, p.polrelid) = $STANDARD
                            and pg_get_expr(p.polwithcheck, p.polrelid) = $STANDARD
                    ))
            """,
            withAccountButNoPolicy.toTypedArray(),
        ).shouldBeEmpty()
    }

    @Test
    fun `every other policy on a table with account_id is for select only`() {
        names(
            """
            select n.nspname || '.' || c.relname || '.' || p.polname
            from pg_policy p
                join pg_class c on c.oid = p.polrelid
                join pg_namespace n on n.oid = c.relnamespace
            where $OURS and p.polname <> 'in_account' and p.polpermissive and p.polcmd <> 'r'
            """,
        ).shouldBeEmpty()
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
                and not exists (
                    select from unnest(c.reloptions) o
                    where lower(o) in (
                        'security_invoker=true', 'security_invoker=on',
                        'security_invoker=yes', 'security_invoker=1'
                    )
                )
            """,
        ).shouldBeEmpty()
    }

    @Test
    fun `there are no materialized views`() {
        names(
            """
            select n.nspname || '.' || c.relname
            from pg_class c
                join pg_namespace n on n.oid = c.relnamespace
            where $OURS and c.relkind = 'm'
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

    @Test
    fun `a table with account_id but no policy exists and has no policy at all`() {
        names(
            """
            select n.nspname || '.' || c.relname
            from pg_class c
                join pg_namespace n on n.oid = c.relnamespace
                join pg_attribute a on a.attrelid = c.oid and a.attname = 'account_id'
            where n.nspname || '.' || c.relname = any(?)
            """,
            withAccountButNoPolicy.toTypedArray(),
        ) shouldBe withAccountButNoPolicy
        names(
            """
            select n.nspname || '.' || c.relname
            from pg_class c
                join pg_namespace n on n.oid = c.relnamespace
            where n.nspname || '.' || c.relname = any(?)
                and (c.relrowsecurity or exists (select from pg_policy p where p.polrelid = c.oid))
            """,
            withAccountButNoPolicy.toTypedArray(),
        ).shouldBeEmpty()
    }

    private fun names(
        sql: String,
        vararg bindings: Any,
    ): Set<String> =
        db.fetch(sql.trimIndent(), *bindings).map { it.get(0, String::class.java) }.toSet()

    private companion object {
        const val STANDARD =
            "'(account_id = ( SELECT platform.current_account() AS current_account))'"

        const val OURS =
            "n.nspname not like 'pg\\_%' and n.nspname not in ('information_schema', 'public')"
    }
}
