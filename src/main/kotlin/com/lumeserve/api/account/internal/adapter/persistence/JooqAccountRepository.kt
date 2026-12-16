package com.lumeserve.api.account.internal.adapter.persistence

import com.lumeserve.api.account.AccountAddress
import com.lumeserve.api.account.internal.adapter.persistence.jooq.tables.references.ACCOUNT_
import com.lumeserve.api.account.internal.adapter.persistence.jooq.tables.references.ACCOUNT_LANGUAGE
import com.lumeserve.api.account.internal.adapter.persistence.jooq.tables.references.ACCOUNT_PRODUCT
import com.lumeserve.api.account.internal.adapter.persistence.jooq.tables.references.PUBLIC_ADDRESS
import com.lumeserve.api.account.internal.core.application.port.AccountRepository
import com.lumeserve.api.account.internal.core.domain.Account
import com.lumeserve.api.account.internal.core.domain.AccountName
import com.lumeserve.api.account.internal.core.domain.PhoneNumber
import com.lumeserve.api.account.internal.core.domain.PublicAddress
import com.lumeserve.api.account.internal.core.domain.error.AccountErrors
import com.lumeserve.api.platform.error.ErrorCode
import com.lumeserve.api.platform.error.FieldError
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.platform.persistence.Keyset
import com.lumeserve.api.platform.persistence.violates
import com.lumeserve.api.platform.web.Cursor
import com.lumeserve.api.platform.web.Page
import com.lumeserve.api.platform.web.PageRequest
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.Module
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.Record
import org.jooq.impl.DSL
import org.springframework.dao.DuplicateKeyException
import org.springframework.stereotype.Repository
import java.time.Instant
import java.util.UUID

@Repository
class JooqAccountRepository(
    private val db: DSLContext,
) : AccountRepository {
    override fun find(id: AccountId): Account? =
        db
            .select(ACCOUNT_.asterisk(), ADDRESS)
            .from(ACCOUNT_)
            .where(ACCOUNT_.ID.eq(id.value))
            .fetchOne()
            ?.let { accountOf(it) }

    override fun lock(id: AccountId): Account? =
        db
            .select(ACCOUNT_.asterisk(), ADDRESS)
            .from(ACCOUNT_)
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

    override fun page(request: PageRequest): Page<Account> {
        val after = request.after?.decode(SORT, NO_FILTERS, BY_NAME.sortValues)
        val products =
            DSL
                .array(
                    DSL
                        .select(ACCOUNT_PRODUCT.PRODUCT)
                        .from(ACCOUNT_PRODUCT)
                        .where(ACCOUNT_PRODUCT.ACCOUNT_ID.eq(ACCOUNT_.ID)),
                ).`as`("products")
        val languages =
            DSL
                .array(
                    DSL
                        .select(ACCOUNT_LANGUAGE.LANGUAGE)
                        .from(ACCOUNT_LANGUAGE)
                        .where(ACCOUNT_LANGUAGE.ACCOUNT_ID.eq(ACCOUNT_.ID))
                        .orderBy(ACCOUNT_LANGUAGE.POSITION),
                ).`as`("languages")
        val rows =
            db
                .select(ACCOUNT_.asterisk(), products, languages, ADDRESS)
                .from(ACCOUNT_)
                .where(BY_NAME.after(after))
                .orderBy(BY_NAME.order)
                .limit(request.limit + 1)
                .fetch { row ->
                    accountOf(
                        row,
                        productsOf(row, products),
                        languagesOf(row.get(languages)),
                    )
                }
        val items = rows.take(request.limit)
        val next = items.lastOrNull()?.takeIf { rows.size > items.size }?.let(::cursorAfter)
        return Page(items, next, total = null)
    }

    override fun count(): Long = db.fetchCount(ACCOUNT_).toLong()

    override fun findByAddress(address: PublicAddress): AccountId? =
        db
            .select(PUBLIC_ADDRESS.ACCOUNT_ID)
            .from(PUBLIC_ADDRESS)
            .where(PUBLIC_ADDRESS.ADDRESS.eq(address.value))
            .fetchOne(PUBLIC_ADDRESS.ACCOUNT_ID)
            ?.let(::AccountId)

    override fun addressesWith(
        product: Module,
        request: PageRequest,
    ): Page<AccountAddress> {
        val filters = mapOf(PRODUCT_FILTER to product.key)
        val after = request.after?.decode(ADDRESS_SORT, filters, BY_ADDRESS.sortValues)
        val rows =
            db
                .select(PUBLIC_ADDRESS.ACCOUNT_ID, PUBLIC_ADDRESS.ADDRESS)
                .from(PUBLIC_ADDRESS)
                .join(ACCOUNT_PRODUCT)
                .on(ACCOUNT_PRODUCT.ACCOUNT_ID.eq(PUBLIC_ADDRESS.ACCOUNT_ID))
                .and(ACCOUNT_PRODUCT.PRODUCT.eq(product.key))
                .where(BY_ADDRESS.after(after))
                .orderBy(BY_ADDRESS.order)
                .limit(request.limit + 1)
                .fetch { (account, address) ->
                    AccountAddress(AccountId(checkNotNull(account)), checkNotNull(address))
                }
        val items = rows.take(request.limit)
        val next =
            items.lastOrNull()?.takeIf { rows.size > items.size }?.let { last ->
                Cursor.encode(ADDRESS_SORT, filters, listOf(last.address), last.account.value)
            }
        return Page(items, next, total = null)
    }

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
        insertLanguages(account.id, account.languages)
        account.address?.let { address ->
            db
                .insertInto(PUBLIC_ADDRESS)
                .set(PUBLIC_ADDRESS.ACCOUNT_ID, account.id.value)
                .set(PUBLIC_ADDRESS.ADDRESS, address.value)
                .set(PUBLIC_ADDRESS.CLAIMED_AT, account.openedAt)
                .execute()
        }
    }

    override fun update(
        account: Account,
        now: Instant,
    ): Boolean {
        val stored = checkNotNull(find(account.id)) { "${account.id} doesn't exist" }
        val current = stored.version == account.version
        val rowChanged =
            stored.name != account.name ||
                stored.logo != account.logo ||
                stored.whatsapp != account.whatsapp ||
                stored.languages != account.languages
        if (!current || (rowChanged && !updateRow(account))) return false
        insertProducts(account.id, account.turnedOn, now)
        deleteProducts(account.id, account.turnedOff)
        if (stored.languages != account.languages) replaceLanguages(account.id, account.languages)
        account.address?.takeIf { it != stored.address }?.let { upsertAddress(account.id, it, now) }
        return true
    }

    private fun upsertAddress(
        account: AccountId,
        address: PublicAddress,
        claimedAt: Instant,
    ) {
        try {
            db
                .insertInto(PUBLIC_ADDRESS)
                .set(PUBLIC_ADDRESS.ACCOUNT_ID, account.value)
                .set(PUBLIC_ADDRESS.ADDRESS, address.value)
                .set(PUBLIC_ADDRESS.CLAIMED_AT, claimedAt)
                .onConflict(PUBLIC_ADDRESS.ACCOUNT_ID)
                .doUpdate()
                .set(PUBLIC_ADDRESS.ADDRESS, address.value)
                .set(PUBLIC_ADDRESS.CLAIMED_AT, claimedAt)
                .execute()
        } catch (duplicate: DuplicateKeyException) {
            if (!duplicate.violates(ADDRESS_KEY)) throw duplicate
            throw Invalid(listOf(FieldError(ADDRESS_FIELD, ErrorCode(AccountErrors.ADDRESS_TAKEN))))
                .apply { initCause(duplicate) }
        }
    }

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

    private fun accountOf(
        row: Record,
        products: Set<Module> = productsOf(checkNotNull(row[ACCOUNT_.ID])),
        languages: Languages = languagesOf(checkNotNull(row[ACCOUNT_.ID])),
    ): Account {
        val account = row.into(ACCOUNT_)
        return Account(
            AccountId(account.id),
            AccountName.of(account.name),
            account.logoKey?.let(::FileKey),
            account.whatsapp?.let(PhoneNumber::of),
            products,
            row.get(ADDRESS)?.let(PublicAddress::of),
            languages,
            account.openedAt,
            account.version,
        )
    }

    private fun insertLanguages(
        account: AccountId,
        languages: Languages,
    ) {
        languages.values.forEachIndexed { index, language ->
            db
                .insertInto(ACCOUNT_LANGUAGE)
                .set(ACCOUNT_LANGUAGE.ACCOUNT_ID, account.value)
                .set(ACCOUNT_LANGUAGE.LANGUAGE, language.key)
                .set(ACCOUNT_LANGUAGE.POSITION, (index + 1).toShort())
                .execute()
        }
    }

    private fun replaceLanguages(
        account: AccountId,
        languages: Languages,
    ) {
        db
            .deleteFrom(ACCOUNT_LANGUAGE)
            .where(ACCOUNT_LANGUAGE.ACCOUNT_ID.eq(account.value))
            .execute()
        insertLanguages(account, languages)
    }

    private fun languagesOf(account: UUID): Languages =
        languagesOf(
            db
                .select(ACCOUNT_LANGUAGE.LANGUAGE)
                .from(ACCOUNT_LANGUAGE)
                .where(ACCOUNT_LANGUAGE.ACCOUNT_ID.eq(account))
                .orderBy(ACCOUNT_LANGUAGE.POSITION)
                .fetch { (key) -> key }
                .toTypedArray(),
        )

    private fun productsOf(account: UUID): Set<Module> =
        db
            .select(ACCOUNT_PRODUCT.PRODUCT)
            .from(ACCOUNT_PRODUCT)
            .where(ACCOUNT_PRODUCT.ACCOUNT_ID.eq(account))
            .fetch { (key) -> productOf(key) }
            .toSet()

    private fun productsOf(
        row: Record,
        products: Field<Array<String?>>,
    ): Set<Module> =
        row
            .get(products)
            .orEmpty()
            .map(::productOf)
            .toSet()

    private fun cursorAfter(account: Account): Cursor =
        Cursor.encode(SORT, NO_FILTERS, listOf(account.name.value), account.id.value)

    private companion object {
        const val SORT = "name"
        const val ADDRESS_SORT = "address"
        const val PRODUCT_FILTER = "product"
        const val ADDRESS_KEY = "public_address_address_key"
        const val ADDRESS_FIELD = "address"
        val NO_FILTERS = emptyMap<String, String>()

        fun productOf(key: String?): Module =
            checkNotNull(key?.let(Module::ofKey)) {
                "Unknown product $key"
            }

        fun languagesOf(keys: Array<String?>?): Languages =
            Languages.of(keys?.map { Language.of(it) })

        val ADDRESS =
            DSL
                .field(
                    DSL
                        .select(PUBLIC_ADDRESS.ADDRESS)
                        .from(PUBLIC_ADDRESS)
                        .where(PUBLIC_ADDRESS.ACCOUNT_ID.eq(ACCOUNT_.ID)),
                ).`as`("address")
        val BY_ADDRESS = Keyset(listOf(PUBLIC_ADDRESS.ADDRESS), PUBLIC_ADDRESS.ACCOUNT_ID)
        val BY_NAME =
            Keyset(
                listOf(ACCOUNT_.NAME.collate(DSL.collation(DSL.name("account", "pt_primary")))),
                ACCOUNT_.ID,
            )
    }
}
