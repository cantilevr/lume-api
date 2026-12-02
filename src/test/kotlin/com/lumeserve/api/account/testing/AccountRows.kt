package com.lumeserve.api.account.testing

import com.lumeserve.api.account.internal.adapter.persistence.jooq.tables.references.ACCOUNT_
import com.lumeserve.api.account.internal.adapter.persistence.jooq.tables.references.ACCOUNT_PRODUCT
import com.lumeserve.api.platform.command.EveryAccount
import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.platform.command.OutsideAccount
import com.lumeserve.api.platform.testing.fixtures.module.FixtureCommand
import com.lumeserve.api.shared.AccountId
import org.jooq.DSLContext
import org.springframework.boot.test.context.TestComponent
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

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
}
