package com.lumeserve.api.account.testing

import com.lumeserve.api.account.internal.adapter.persistence.JooqAccountRepository
import com.lumeserve.api.account.internal.adapter.persistence.jooq.tables.references.ACCOUNT_
import com.lumeserve.api.account.internal.adapter.persistence.jooq.tables.references.ACCOUNT_LANGUAGE
import com.lumeserve.api.account.internal.adapter.persistence.jooq.tables.references.ACCOUNT_PRODUCT
import com.lumeserve.api.account.internal.adapter.persistence.jooq.tables.references.PUBLIC_ADDRESS
import com.lumeserve.api.platform.command.EveryAccount
import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.platform.command.OutsideAccount
import com.lumeserve.api.platform.testing.fixtures.module.FixtureCommand
import com.lumeserve.api.platform.testing.fixtures.planOf
import com.lumeserve.api.platform.web.PageRequest
import com.lumeserve.api.shared.AccountId
import org.jooq.DSLContext
import org.springframework.boot.test.context.TestComponent
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@TestComponent
@Suppress("UnusedParameter")
class AccountRows(
    private val db: DSLContext,
    private val command: FixtureCommand,
) {
    @Transactional(readOnly = true)
    fun idsIn(
        @InAccount account: AccountId,
    ): List<UUID> = db.select(ACCOUNT_.ID).from(ACCOUNT_).fetch { (id) -> id }

    @Transactional(readOnly = true)
    @OutsideAccount
    fun countOutside(): Int = db.fetchCount(ACCOUNT_)

    @Transactional(readOnly = true)
    @EveryAccount
    fun idsEvery(): List<UUID> = db.select(ACCOUNT_.ID).from(ACCOUNT_).fetch { (id) -> id }

    @Transactional(readOnly = true)
    @EveryAccount
    fun planOfPage(request: PageRequest): String =
        db.planOf { JooqAccountRepository(it).page(request) }

    @Transactional
    fun renameIn(
        @InAccount account: AccountId,
        target: AccountId,
        name: String,
    ): Int {
        command.logUnlessRunning(account)
        return db
            .update(ACCOUNT_)
            .set(ACCOUNT_.NAME, name)
            .where(ACCOUNT_.ID.eq(target.value))
            .execute()
    }

    @Transactional
    fun insertIn(
        @InAccount account: AccountId,
        other: AccountId,
    ): Int {
        command.logUnlessRunning(account)
        return db
            .insertInto(ACCOUNT_)
            .set(ACCOUNT_.ID, other.value)
            .set(ACCOUNT_.NAME, "Other")
            .set(ACCOUNT_.OPENED_AT, Instant.now())
            .set(ACCOUNT_.VERSION, 0)
            .execute()
    }

    @Transactional
    fun addLanguageIn(
        @InAccount account: AccountId,
        to: AccountId,
        language: String,
        position: Int,
    ): Int {
        command.logUnlessRunning(account)
        return db
            .insertInto(ACCOUNT_LANGUAGE)
            .set(ACCOUNT_LANGUAGE.ACCOUNT_ID, to.value)
            .set(ACCOUNT_LANGUAGE.LANGUAGE, language)
            .set(ACCOUNT_LANGUAGE.POSITION, position.toShort())
            .execute()
    }

    @Transactional
    fun rewriteLanguagesIn(
        @InAccount account: AccountId,
        written: List<Pair<String, Int>>,
    ) {
        command.logUnlessRunning(account)
        db
            .deleteFrom(
                ACCOUNT_LANGUAGE,
            ).where(ACCOUNT_LANGUAGE.ACCOUNT_ID.eq(account.value))
            .execute()
        written.forEach { (language, position) ->
            addLanguageIn(account, account, language, position)
        }
    }

    @Transactional(readOnly = true)
    fun addressesIn(
        @InAccount account: AccountId,
    ): Map<UUID, String> =
        db
            .select(PUBLIC_ADDRESS.ACCOUNT_ID, PUBLIC_ADDRESS.ADDRESS)
            .from(PUBLIC_ADDRESS)
            .fetch()
            .associate { (id, address) -> checkNotNull(id) to checkNotNull(address) }

    @Transactional(readOnly = true)
    fun claimedAt(
        @InAccount account: AccountId,
    ): Instant? =
        db
            .select(PUBLIC_ADDRESS.CLAIMED_AT)
            .from(PUBLIC_ADDRESS)
            .where(PUBLIC_ADDRESS.ACCOUNT_ID.eq(account.value))
            .fetchOne { (claimedAt) -> claimedAt }

    @Transactional
    fun insertAddressIn(
        @InAccount account: AccountId,
        to: AccountId,
        address: String,
    ): Int {
        command.logUnlessRunning(account)
        return db
            .insertInto(PUBLIC_ADDRESS)
            .set(PUBLIC_ADDRESS.ACCOUNT_ID, to.value)
            .set(PUBLIC_ADDRESS.ADDRESS, address)
            .set(PUBLIC_ADDRESS.CLAIMED_AT, Instant.now())
            .execute()
    }

    @Transactional(readOnly = true)
    fun languagesIn(
        @InAccount account: AccountId,
    ): List<String> =
        db
            .select(ACCOUNT_LANGUAGE.LANGUAGE)
            .from(ACCOUNT_LANGUAGE)
            .orderBy(ACCOUNT_LANGUAGE.POSITION)
            .fetch { (language) -> checkNotNull(language) }

    @Transactional
    fun deleteIn(
        @InAccount account: AccountId,
        target: AccountId,
    ): Int {
        command.logUnlessRunning(account)
        return db.deleteFrom(ACCOUNT_).where(ACCOUNT_.ID.eq(target.value)).execute()
    }

    @Transactional
    fun moveIn(
        @InAccount account: AccountId,
        to: AccountId,
    ): Int {
        command.logUnlessRunning(account)
        return db
            .update(ACCOUNT_)
            .set(ACCOUNT_.ID, to.value)
            .where(ACCOUNT_.ID.eq(account.value))
            .execute()
    }

    @Transactional
    @EveryAccount
    fun renameEvery(
        target: AccountId,
        name: String,
    ): Int =
        db
            .update(ACCOUNT_)
            .set(ACCOUNT_.NAME, name)
            .where(ACCOUNT_.ID.eq(target.value))
            .execute()

    @Transactional(readOnly = true)
    @EveryAccount
    fun productsEvery(): Map<UUID, List<String>> =
        db
            .select(ACCOUNT_PRODUCT.ACCOUNT_ID, ACCOUNT_PRODUCT.PRODUCT)
            .from(ACCOUNT_PRODUCT)
            .fetchGroups({ checkNotNull(it.value1()) }, { checkNotNull(it.value2()) })

    @Transactional(readOnly = true)
    fun productAccountsIn(
        @InAccount account: AccountId,
    ): Set<UUID> =
        db
            .select(ACCOUNT_PRODUCT.ACCOUNT_ID)
            .from(ACCOUNT_PRODUCT)
            .fetchSet { (id) -> checkNotNull(id) }

    @Transactional(readOnly = true)
    @OutsideAccount
    fun countProductsOutside(): Int = db.fetchCount(ACCOUNT_PRODUCT)

    @Transactional
    @EveryAccount
    fun deleteProductsEvery(target: AccountId): Int =
        db.deleteFrom(ACCOUNT_PRODUCT).where(ACCOUNT_PRODUCT.ACCOUNT_ID.eq(target.value)).execute()

    @Transactional
    fun takeProductsAsAdminIn(
        @InAccount account: AccountId,
        from: AccountId,
    ): Int {
        command.logUnlessRunning(account)
        db.fetch("select set_config('app.admin', 'on', true)")
        return db
            .update(ACCOUNT_PRODUCT)
            .set(ACCOUNT_PRODUCT.ACCOUNT_ID, account.value)
            .where(ACCOUNT_PRODUCT.ACCOUNT_ID.eq(from.value))
            .execute()
    }

    @Transactional
    fun insertProductIn(
        @InAccount account: AccountId,
        other: AccountId,
    ): Int {
        command.logUnlessRunning(account)
        return db
            .insertInto(ACCOUNT_PRODUCT)
            .set(ACCOUNT_PRODUCT.ACCOUNT_ID, other.value)
            .set(ACCOUNT_PRODUCT.PRODUCT, "menu")
            .set(ACCOUNT_PRODUCT.TURNED_ON_AT, Instant.now())
            .execute()
    }

    @Transactional(readOnly = true)
    @OutsideAccount
    fun productConstraint(): String =
        db
            .fetchSingle(
                """
                select pg_get_constraintdef(c.oid)
                from pg_constraint c
                where c.conrelid = 'account.account_product'::regclass
                    and c.contype = 'c'
                    and pg_get_constraintdef(c.oid) like '%product%'
                """.trimIndent(),
            ).get(0, String::class.java)

    @Transactional
    fun holdingLock(
        @InAccount account: AccountId,
        held: CountDownLatch,
        release: CountDownLatch,
        holder: AtomicInteger,
    ) {
        command.logUnlessRunning(account)
        db
            .select(ACCOUNT_.ID)
            .from(ACCOUNT_)
            .forUpdate()
            .fetch()
        holder.set(db.fetchSingle("select pg_backend_pid()").get(0, Int::class.java))
        held.countDown()
        check(release.await(WAIT_SECONDS, TimeUnit.SECONDS)) { "The test never released the lock" }
    }

    fun waitingBehind(holder: Int): Int =
        db
            .fetchSingle(
                "select count(*) from pg_stat_activity where ? = any(pg_blocking_pids(pid))",
                holder,
            ).get(0, Int::class.java)

    fun queuedBehind(holder: Int): Int =
        db
            .fetchSingle(
                """
                with recursive queued(pid) as (
                  select pid from pg_stat_activity where ? = any(pg_blocking_pids(pid))
                  union
                  select a.pid from pg_stat_activity a
                  join queued q on q.pid = any(pg_blocking_pids(a.pid))
                )
                select count(*) from queued
                """.trimIndent(),
                holder,
            ).get(0, Int::class.java)

    @Transactional(readOnly = true)
    fun turnedOnAt(
        @InAccount account: AccountId,
    ): Map<String, Instant> =
        db
            .select(ACCOUNT_PRODUCT.PRODUCT, ACCOUNT_PRODUCT.TURNED_ON_AT)
            .from(ACCOUNT_PRODUCT)
            .fetchMap({ checkNotNull(it.value1()) }, { checkNotNull(it.value2()) })

    @Transactional(readOnly = true)
    fun versionOf(
        @InAccount account: AccountId,
    ): Long =
        db.select(ACCOUNT_.VERSION).from(ACCOUNT_).fetchSingle { (version) ->
            checkNotNull(version)
        }

    private companion object {
        const val WAIT_SECONDS = 10L
    }
}
