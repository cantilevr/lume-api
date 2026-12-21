package com.lumeserve.api.platform.testing.fixtures.module

import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.platform.command.OutsideAccount
import com.lumeserve.api.platform.persistence.ChangeHistory
import com.lumeserve.api.platform.testing.fixtures.module.jooq.tables.references.WIDGET
import com.lumeserve.api.shared.AccountId
import org.jooq.DSLContext
import org.springframework.boot.test.context.TestComponent
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@TestComponent
class ErasingWidgets(
    private val db: DSLContext,
    private val history: ChangeHistory,
    private val command: FixtureCommand,
) {
    @Transactional
    fun removeAndErase(
        @InAccount account: AccountId,
        id: UUID,
    ): Int {
        command.logUnlessRunning(account)
        db.deleteFrom(WIDGET).where(WIDGET.ID.eq(id)).execute()
        return history.erase(account, TABLE, listOf(id))
    }

    @Transactional
    fun erase(
        @InAccount account: AccountId,
        ids: List<UUID>,
        table: String = TABLE,
    ): Int {
        command.logUnlessRunning(account)
        return history.erase(account, table, ids)
    }

    @Transactional
    fun eraseShadowingCatalog(
        @InAccount account: AccountId,
        ids: List<UUID>,
        table: String,
    ): Int {
        command.logUnlessRunning(account)
        val (schema, name) = table.split(".")
        db.execute("create temp table pg_namespace (oid oid, nspname name) on commit drop")
        db.execute(
            "create temp table pg_class (oid oid, relname name, relnamespace oid) on commit drop",
        )
        db.execute(
            "create temp table pg_trigger (tgrelid oid, tgname name, tgfoid oid) on commit drop",
        )
        db.execute("insert into pg_temp.pg_namespace values (1, ?)", schema)
        db.execute("insert into pg_temp.pg_class values (2, ?, 1)", name)
        db.execute(
            "insert into pg_temp.pg_trigger values (2, 'record_change', 'platform.record_change'::regproc)",
        )
        return history.erase(account, table, ids)
    }

    @Transactional
    fun eraseThroughOwnTable(
        @InAccount account: AccountId,
        ids: List<UUID>,
    ): Int {
        command.logUnlessRunning(account)
        db.execute(
            "create function pg_temp.smuggled() returns uuid language plpgsql as " +
                "$$ begin raise exception '$SMUGGLED'; end $$",
        )
        db.execute("create temp table smuggled (id uuid primary key)")
        db.execute("grant select on smuggled to public")
        db.execute("alter table smuggled enable row level security")
        db.execute("create policy smuggled on smuggled using (pg_temp.smuggled() is not null)")
        db.execute(
            "create trigger record_change after insert on smuggled" +
                " for each row execute function platform.record_change()",
        )
        db.execute("insert into smuggled values (?)", ids.first())
        val schema = db.fetchValue("select pg_my_temp_schema()::regnamespace::text") as String
        return history.erase(account, "$schema.smuggled", ids)
    }

    @Transactional
    fun eraseOutsideCommand(
        @InAccount account: AccountId,
        ids: List<UUID>,
    ): Int = history.erase(account, TABLE, ids)

    @Transactional
    @OutsideAccount
    fun eraseOutsideAccount(ids: List<UUID>): Int =
        db
            .fetchSingle("select platform.erase_changes(?, ?::uuid[])", TABLE, ids.toTypedArray())
            .get(0, Int::class.java)

    companion object {
        const val TABLE = "test_module.widget"
        const val SMUGGLED = "smuggled code ran"
    }
}
