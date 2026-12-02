package com.lumeserve.api.account.internal.adapter.persistence

import com.lumeserve.api.account.internal.adapter.persistence.jooq.tables.records.AccountRecord
import com.lumeserve.api.account.internal.adapter.persistence.jooq.tables.references.ACCOUNT_
import com.lumeserve.api.account.internal.adapter.persistence.jooq.tables.references.ACCOUNT_PRODUCT
import com.lumeserve.api.account.internal.core.application.port.AccountRepository
import com.lumeserve.api.account.internal.core.domain.Account
import com.lumeserve.api.account.internal.core.domain.AccountName
import com.lumeserve.api.account.internal.core.domain.PhoneNumber
import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Module
import org.jooq.DSLContext
import org.springframework.stereotype.Repository
import java.time.Instant
import java.util.UUID

@Repository
class JooqAccountRepository(
    private val db: DSLContext,
) : AccountRepository {
    override fun find(id: AccountId): Account? =
        db
            .selectFrom(ACCOUNT_)
            .where(ACCOUNT_.ID.eq(id.value))
            .fetchOne()
            ?.let { accountOf(it) }

    override fun lock(id: AccountId): Account? =
        db
            .selectFrom(ACCOUNT_)
            .where(ACCOUNT_.ID.eq(id.value))
            .forUpdate()
            .fetchOne()
            ?.let { accountOf(it) }

    override fun ids(): List<AccountId> =
        db
            .select(ACCOUNT_.ID)
            .from(ACCOUNT_)
            .orderBy(ACCOUNT_.ID)
            .fetch { (id) -> AccountId(checkNotNull(id)) }

    override fun insert(account: Account) {
        db
            .insertInto(ACCOUNT_)
            .set(ACCOUNT_.ID, account.id.value)
            .set(ACCOUNT_.NAME, account.name.value)
            .set(ACCOUNT_.LOGO_KEY, account.logo?.value)
            .set(ACCOUNT_.WHATSAPP, account.whatsapp?.international)
            .set(ACCOUNT_.OPENED_AT, account.openedAt)
            .set(ACCOUNT_.VERSION, account.version)
            .execute()
        insertProducts(account.id, account.products, account.openedAt)
    }

    override fun update(
        account: Account,
        now: Instant,
    ): Boolean {
        val stored = checkNotNull(find(account.id)) { "${account.id} doesn't exist" }
        if (rowChanged(stored, account) && !updateRow(account)) return false
        insertProducts(account.id, account.turnedOn, now)
        deleteProducts(account.id, account.turnedOff)
        return true
    }

    private fun rowChanged(
        stored: Account,
        account: Account,
    ): Boolean =
        stored.name != account.name ||
            stored.logo != account.logo ||
            stored.whatsapp != account.whatsapp

    private fun updateRow(account: Account): Boolean =
        db
            .update(ACCOUNT_)
            .set(ACCOUNT_.NAME, account.name.value)
            .set(ACCOUNT_.LOGO_KEY, account.logo?.value)
            .set(ACCOUNT_.WHATSAPP, account.whatsapp?.international)
            .set(ACCOUNT_.VERSION, ACCOUNT_.VERSION.plus(1))
            .where(ACCOUNT_.ID.eq(account.id.value))
            .and(ACCOUNT_.VERSION.eq(account.version))
            .execute() == 1

    private fun insertProducts(
        account: AccountId,
        products: Set<Module>,
        turnedOnAt: Instant,
    ) {
        products.sortedBy { it.key }.forEach { product ->
            db
                .insertInto(ACCOUNT_PRODUCT)
                .set(ACCOUNT_PRODUCT.ACCOUNT_ID, account.value)
                .set(ACCOUNT_PRODUCT.PRODUCT, product.key)
                .set(ACCOUNT_PRODUCT.TURNED_ON_AT, turnedOnAt)
                .execute()
        }
    }

    private fun deleteProducts(
        account: AccountId,
        products: Set<Module>,
    ) {
        if (products.isEmpty()) return
        db
            .deleteFrom(ACCOUNT_PRODUCT)
            .where(ACCOUNT_PRODUCT.ACCOUNT_ID.eq(account.value))
            .and(ACCOUNT_PRODUCT.PRODUCT.`in`(products.map { it.key }))
            .execute()
    }

    private fun accountOf(row: AccountRecord): Account =
        Account(
            AccountId(row.id),
            AccountName.of(row.name),
            row.logoKey?.let(::FileKey),
            row.whatsapp?.let(PhoneNumber::of),
            productsOf(row.id),
            row.openedAt,
            row.version,
        )

    private fun productsOf(account: UUID): Set<Module> =
        db
            .select(ACCOUNT_PRODUCT.PRODUCT)
            .from(ACCOUNT_PRODUCT)
            .where(ACCOUNT_PRODUCT.ACCOUNT_ID.eq(account))
            .fetch { (key) -> checkNotNull(key?.let(Module::ofKey)) { "Unknown product $key" } }
            .toSet()
}
