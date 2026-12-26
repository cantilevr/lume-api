package com.lumeserve.api.cellar.testing

import com.lumeserve.api.cellar.internal.adapter.persistence.JooqWineRepository
import com.lumeserve.api.cellar.internal.adapter.persistence.jooq.Cellar.Companion.CELLAR
import com.lumeserve.api.cellar.internal.adapter.persistence.jooq.tables.references.WINE
import com.lumeserve.api.cellar.internal.adapter.persistence.jooq.tables.references.WINE_GRAPE
import com.lumeserve.api.cellar.internal.core.application.port.WineQuery
import com.lumeserve.api.cellar.internal.core.application.service.SameWines
import com.lumeserve.api.cellar.internal.core.domain.WineFacts
import com.lumeserve.api.listing.TranslatedText
import com.lumeserve.api.platform.command.EveryAccount
import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.platform.command.OutsideAccount
import com.lumeserve.api.platform.testing.fixtures.TestPostgres
import com.lumeserve.api.platform.testing.fixtures.module.FixtureCommand
import com.lumeserve.api.platform.testing.fixtures.planOf
import com.lumeserve.api.platform.web.PageRequest
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.ListingId
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.Table
import org.jooq.impl.DSL
import org.springframework.boot.test.context.TestComponent
import org.springframework.transaction.annotation.Transactional
import java.sql.DriverManager
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@TestComponent
@Suppress("UnusedParameter")
class WineRows(
    private val db: DSLContext,
    private val command: FixtureCommand,
    private val same: SameWines,
    private val wines: WineBuilder,
) {
    @Transactional(readOnly = true)
    fun idsIn(
        @InAccount account: AccountId,
        table: String,
    ): Set<UUID> {
        val rows = tableNamed(table)
        return db.select(rows.id).from(rows).fetchSet { (id) -> checkNotNull(id) }
    }

    @Transactional(readOnly = true)
    fun grapesIn(
        @InAccount account: AccountId,
        wine: ListingId,
    ): List<Pair<Int, String>> =
        db
            .select(WINE_GRAPE.POSITION, WINE_GRAPE.GRAPE)
            .from(WINE_GRAPE)
            .where(WINE_GRAPE.WINE_ID.eq(wine.value))
            .orderBy(WINE_GRAPE.POSITION)
            .fetch { (position, grape) -> checkNotNull(position).toInt() to checkNotNull(grape) }

    @Transactional
    fun copyIn(
        @InAccount account: AccountId,
        table: String,
        row: UUID,
        to: AccountId,
    ): Int {
        command.logUnlessRunning(account)
        val rows = tableNamed(table)
        val copied =
            rows.fields().map { field ->
                when (field.name) {
                    "account_id" -> DSL.`val`(to.value, rows.accountId)
                    "id" -> DSL.`val`(UUID.randomUUID(), rows.id)
                    else -> field
                }
            }
        return db
            .insertInto(rows)
            .columns(*rows.fields())
            .select(DSL.select(copied).from(rows).where(rows.id.eq(row)))
            .execute()
    }

    @Transactional
    fun changeIn(
        @InAccount account: AccountId,
        table: String,
        rows: Set<UUID>,
    ): Int {
        command.logUnlessRunning(account)
        val target = tableNamed(table)
        return db
            .update(target)
            .set(target.id, target.id)
            .where(target.id.`in`(rows))
            .execute()
    }

    @Transactional
    fun moveIn(
        @InAccount account: AccountId,
        table: String,
        rows: Set<UUID>,
        to: AccountId,
    ): Int {
        command.logUnlessRunning(account)
        val target = tableNamed(table)
        return db
            .update(target)
            .set(target.accountId, to.value)
            .where(target.id.`in`(rows))
            .execute()
    }

    @Transactional(readOnly = true)
    @OutsideAccount
    fun countOutside(table: String): Int = db.fetchCount(tableNamed(table))

    @Transactional(readOnly = true)
    @EveryAccount
    fun idsEvery(table: String): Set<UUID> {
        val rows = tableNamed(table)
        return db.select(rows.id).from(rows).fetchSet { (id) -> checkNotNull(id) }
    }

    @Transactional
    @EveryAccount
    fun changeEvery(rows: Set<UUID>): Int =
        db
            .update(WINE)
            .set(WINE.STATUS, "DRAFT")
            .where(WINE.ID.`in`(rows))
            .execute()

    @Transactional
    @EveryAccount
    fun deleteEvery(rows: Set<UUID>): Int = db.deleteFrom(WINE).where(WINE.ID.`in`(rows)).execute()

    /** Of the rows it reaches: how many it changed, then how many it deleted. */
    @Transactional
    fun changeAndDeleteAsAdminIn(
        @InAccount account: AccountId,
        rows: Set<UUID>,
    ): Pair<Int, Int> {
        command.logUnlessRunning(account)
        db.fetch("select set_config('app.admin', 'on', true)")
        val changed =
            db
                .update(WINE)
                .set(WINE.STATUS, "DRAFT")
                .where(WINE.ID.`in`(rows))
                .execute()
        val deleted = db.deleteFrom(WINE).where(WINE.ID.`in`(rows)).execute()
        return changed to deleted
    }

    @Transactional
    fun deleteIn(
        @InAccount account: AccountId,
        table: String,
        rows: Set<UUID>,
    ): Int {
        command.logUnlessRunning(account)
        val target = tableNamed(table)
        return db.deleteFrom(target).where(target.id.`in`(rows)).execute()
    }

    @Transactional
    fun addWineIn(
        @InAccount account: AccountId,
        vintage: Int? = null,
        alcohol: Int? = null,
        status: String = "DRAFT",
    ): UUID {
        command.logUnlessRunning(account)
        val id = UUID.randomUUID()
        db
            .insertInto(WINE)
            .set(WINE.ACCOUNT_ID, account.value)
            .set(WINE.ID, id)
            .set(WINE.VINTAGE, vintage?.toShort())
            .set(WINE.ALCOHOL, alcohol?.toShort())
            .set(WINE.STATUS, status)
            .set(WINE.CREATED_AT, Instant.now())
            .set(WINE.VERSION, 0L)
            .execute()
        return id
    }

    @Transactional
    fun addGrapeIn(
        @InAccount account: AccountId,
        wine: ListingId,
        position: Int,
        grape: String,
    ): UUID {
        command.logUnlessRunning(account)
        val id = UUID.randomUUID()
        db
            .insertInto(WINE_GRAPE)
            .set(WINE_GRAPE.ACCOUNT_ID, account.value)
            .set(WINE_GRAPE.ID, id)
            .set(WINE_GRAPE.WINE_ID, wine.value)
            .set(WINE_GRAPE.POSITION, position.toShort())
            .set(WINE_GRAPE.GRAPE, grape)
            .execute()
        return id
    }

    @Transactional
    @Suppress("LongParameterList")
    fun changingHeld(
        @InAccount account: AccountId,
        wine: ListingId,
        producer: String,
        held: CountDownLatch,
        release: CountDownLatch,
        holder: AtomicInteger,
    ) {
        command.logUnlessRunning(account)
        db
            .update(WINE)
            .set(WINE.PRODUCER, producer)
            .set(WINE.VERSION, WINE.VERSION.plus(1))
            .where(WINE.ID.eq(wine.value))
            .execute()
        holder.set(db.fetchSingle("select pg_backend_pid()").get(0, Int::class.java))
        held.countDown()
        check(
            release.await(WAIT_SECONDS, TimeUnit.SECONDS),
        ) { "The test never released the change" }
    }

    @Transactional
    @Suppress("LongParameterList")
    fun addingHeld(
        @InAccount account: AccountId,
        facts: WineFacts,
        name: TranslatedText,
        held: CountDownLatch,
        release: CountDownLatch,
        holder: AtomicInteger,
    ): ListingId {
        command.logUnlessRunning(account)
        same.lock(account)
        val record = wines.aWine(account, facts, name)
        holder.set(db.fetchSingle("select pg_backend_pid()").get(0, Int::class.java))
        held.countDown()
        check(release.await(WAIT_SECONDS, TimeUnit.SECONDS)) { "The test never released the add" }
        return record.listing.id
    }

    @Transactional(readOnly = true)
    @OutsideAccount
    fun waitingBehind(holder: Int): Int =
        db
            .fetchSingle(
                "select count(*) from pg_stat_activity where ? = any(pg_blocking_pids(pid))",
                holder,
            ).get(0, Int::class.java)

    @Transactional(readOnly = true)
    fun planOfPage(
        @InAccount account: AccountId,
        request: PageRequest,
    ): String = db.planOf { JooqWineRepository(it).page(account, request, WineQuery()) }

    @Transactional(readOnly = true)
    @OutsideAccount
    fun definitionOf(index: String): String =
        db
            .fetchSingle("select pg_get_indexdef(?::regclass)", "cellar.$index")
            .get(0, String::class.java)

    fun refusingGrape(grape: String): AutoCloseable {
        asOwner(
            "create function cellar.refuse_grape() returns trigger language plpgsql as $$ begin " +
                "if new.grape = '$grape' then " +
                "raise unique_violation using constraint = 'wine_grape_grape_key'; " +
                "end if; return new; end $$",
            "create trigger refuse_grape before insert on cellar.wine_grape" +
                " for each row execute function cellar.refuse_grape()",
        )
        return AutoCloseable {
            asOwner(
                "drop trigger refuse_grape on cellar.wine_grape",
                "drop function cellar.refuse_grape()",
            )
        }
    }

    private fun asOwner(vararg statements: String) =
        DriverManager
            .getConnection(TestPostgres.container.jdbcUrl, TestPostgres.OWNER, TestPostgres.OWNER)
            .use { connection ->
                connection.createStatement().use { statement ->
                    statements.forEach(statement::execute)
                }
            }

    private fun tableNamed(name: String): Table<*> =
        checkNotNull(CELLAR.getTable(name)) {
            "No table $name"
        }

    private val Table<*>.id: Field<UUID?> get() = checkNotNull(field("id", UUID::class.java))

    private val Table<*>.accountId: Field<UUID?> get() =
        checkNotNull(
            field("account_id", UUID::class.java),
        )

    private companion object {
        const val WAIT_SECONDS = 10L
    }
}
