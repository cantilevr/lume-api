package com.lumeserve.api.platform.persistence

import com.lumeserve.api.platform.testing.IntegrationTest
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import org.jooq.DSLContext
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import

@IntegrationTest
@SpringBootTest
@Import(TestDatabase::class)
class TenancyRulesTest(
    private val db: DSLContext,
) {
    private val belongingToNoAccount =
        setOf(
            "platform.shedlock",
            "platform.event_publication",
            "account.account",
            "identity.person",
            "identity.magic_link",
            "identity.session",
            "identity.oauth_client",
            "identity.oauth_authorization",
            "identity.oauth_token",
        )

    @Test
    fun `every table with account_id has in_account and never an empty account_id`() {
        names(
            """
            select n.nspname || '.' || c.relname
            from pg_class c
                join pg_namespace n on n.oid = c.relnamespace
                join pg_attribute a on a.attrelid = c.oid and a.attname = 'account_id'
            where $OURS and c.relkind in ('r', 'p')
                and (not c.relrowsecurity
                    or not a.attnotnull
                    or not exists (
                        select from pg_policy p
                        where p.polrelid = c.oid and p.polname = 'in_account'
                            and p.polcmd = '*' and p.polpermissive
                            and ($POLICY_ON_ONE_LINE = $STANDARD or $POLICY_ON_ONE_LINE like $EVERY_ACCOUNT)
                            and pg_get_expr(p.polwithcheck, p.polrelid) = $STANDARD
                    ))
            """,
        ).shouldBeEmpty()
    }

    @Test
    fun `every table with account_id but the command log's own has the history trigger`() {
        names(
            """
            select n.nspname || '.' || c.relname
            from pg_class c
                join pg_namespace n on n.oid = c.relnamespace
                join pg_attribute a on a.attrelid = c.oid and a.attname = 'account_id'
            where $OURS and c.relkind in ('r', 'p')
                and n.nspname || '.' || c.relname not in ('platform.command', 'platform.command_change')
                and not exists (
                    select from pg_trigger g
                    where g.tgrelid = c.oid and g.tgname = 'record_change'
                        and g.tgfoid = 'platform.record_change'::regproc
                )
            """,
        ).shouldBeEmpty()
    }

    @Test
    fun `an in_account that reads app_admin is held to the account for every write`() {
        names(
            """
            select n.nspname || '.' || c.relname
            from pg_policy p
                join pg_class c on c.oid = p.polrelid
                join pg_namespace n on n.oid = c.relnamespace
            where $OURS and p.polname = 'in_account'
                and $POLICY_ON_ONE_LINE like $EVERY_ACCOUNT
                and (
                    select count(distinct w.polcmd) from pg_policy w
                    where w.polrelid = c.oid and not w.polpermissive and w.polcmd in ('w', 'd')
                        and pg_get_expr(w.polqual, w.polrelid) = $STANDARD
                ) <> 2
            """,
        ).shouldBeEmpty()
    }

    @Test
    fun `an in_account that reads app_admin lets through only what tenancy names`() {
        // when
        val read =
            db
                .fetch(
                    """
                    select n.nspname || '.' || c.relname,
                        btrim(substring($POLICY_ON_ONE_LINE from '^CASE WHEN .* THEN (.*) ELSE .* END$'))
                    from pg_policy p
                        join pg_class c on c.oid = p.polrelid
                        join pg_namespace n on n.oid = c.relnamespace
                    where $OURS and p.polname = 'in_account'
                        and $POLICY_ON_ONE_LINE like $EVERY_ACCOUNT
                    """.trimIndent(),
                ).associate { it.get(0, String::class.java) to it.get(1, String::class.java) }

        // then
        read shouldBe
            mapOf(
                "account.account_product" to "true",
                "account.account_language" to "true",
                "cellar.wine" to "(status = 'PUBLISHED'::text)",
            )
    }

    @Test
    fun `only the policies tenancy names read app_admin`() {
        names(
            """
            select n.nspname || '.' || c.relname || '.' || p.polname
            from pg_policy p
                join pg_class c on c.oid = p.polrelid
                join pg_namespace n on n.oid = c.relnamespace
            where $OURS and (
                coalesce(pg_get_expr(p.polqual, p.polrelid), '') like '%app.admin%'
                or coalesce(pg_get_expr(p.polwithcheck, p.polrelid), '') like '%app.admin%'
            )
            """,
        ) shouldBe
            setOf(
                "account.account.in_account_or_admin",
                "account.account_product.in_account",
                "account.account_language.in_account",
                "cellar.wine.in_account",
            )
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
                and exists (
                    select from pg_attribute a
                    where a.attrelid = c.oid and a.attname = 'account_id' and not a.attisdropped
                )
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
    fun `no function but erase_changes runs with its owner's rights`() {
        names(
            """
            select n.nspname || '.' || p.proname
            from pg_proc p
                join pg_namespace n on n.oid = p.pronamespace
            where $OURS and p.prosecdef
            """,
        ) shouldBe setOf("platform.erase_changes")
    }

    private fun names(sql: String): Set<String> =
        db.fetch(sql.trimIndent()).map { it.get(0, String::class.java) }.toSet()

    private companion object {
        const val STANDARD =
            "'(account_id = ( SELECT platform.current_account() AS current_account))'"

        /** Any read for app.admin, else the standard check: a `like` pattern. */
        const val EVERY_ACCOUNT =
            "'CASE WHEN (current_setting(''app.admin''::text, true) = ''on''::text) THEN % " +
                "ELSE (account_id = ( SELECT platform.current_account() AS current_account)) END'"

        const val POLICY_ON_ONE_LINE =
            "btrim(regexp_replace(pg_get_expr(p.polqual, p.polrelid), '\\s+', ' ', 'g'))"

        const val OURS =
            "n.nspname not like 'pg\\_%' and n.nspname not in ('information_schema', 'public')"
    }
}
