package com.lumeserve.api.listing.testing

import com.lumeserve.api.listing.internal.adapter.persistence.jooq.Listing.Companion.LISTING
import com.lumeserve.api.listing.internal.adapter.persistence.jooq.tables.references.OFFER
import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.platform.command.OutsideAccount
import com.lumeserve.api.platform.testing.fixtures.module.FixtureCommand
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.ListingId
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.Table
import org.jooq.impl.DSL
import org.springframework.boot.test.context.TestComponent
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@TestComponent
@Suppress("UnusedParameter")
class ListingRows(
    private val db: DSLContext,
    private val command: FixtureCommand,
) {
    @Transactional(readOnly = true)
    fun idsIn(
        @InAccount account: AccountId,
        table: String,
    ): Set<UUID> {
        val rows = tableNamed(table)
        return db.select(rows.id).from(rows).fetchSet { (id) -> checkNotNull(id) }
    }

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
    @Suppress("LongParameterList")
    fun addOfferIn(
        @InAccount account: AccountId,
        listing: ListingId,
        position: Int,
        quantity: Pair<Int?, String?>,
        units: Int,
        price: Pair<Long, String>,
    ): UUID {
        command.logUnlessRunning(account)
        val id = UUID.randomUUID()
        db
            .insertInto(OFFER)
            .set(OFFER.ACCOUNT_ID, account.value)
            .set(OFFER.ID, id)
            .set(OFFER.LISTING_ID, listing.value)
            .set(OFFER.POSITION, position.toShort())
            .set(OFFER.QUANTITY_AMOUNT, quantity.first)
            .set(OFFER.QUANTITY_UNIT, quantity.second)
            .set(OFFER.UNITS, units)
            .set(OFFER.PRICE_CENTS, price.first)
            .set(OFFER.PRICE_CURRENCY, price.second)
            .execute()
        return id
    }

    private fun tableNamed(name: String): Table<*> =
        checkNotNull(LISTING.getTable(name)) {
            "No table $name"
        }

    private val Table<*>.id: Field<UUID?> get() = checkNotNull(field("id", UUID::class.java))

    private val Table<*>.accountId: Field<UUID?> get() =
        checkNotNull(
            field("account_id", UUID::class.java),
        )
}
