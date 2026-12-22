package com.lumeserve.api.cellar.internal.adapter.persistence

import com.lumeserve.api.cellar.internal.adapter.persistence.jooq.tables.references.WINE
import com.lumeserve.api.cellar.internal.adapter.persistence.jooq.tables.references.WINE_GRAPE
import com.lumeserve.api.cellar.internal.core.application.port.SuggestionField
import com.lumeserve.api.cellar.internal.core.application.port.WineFilters
import com.lumeserve.api.cellar.internal.core.application.port.WineQuery
import com.lumeserve.api.cellar.internal.core.application.port.WineRepository
import com.lumeserve.api.cellar.internal.core.domain.Alcohol
import com.lumeserve.api.cellar.internal.core.domain.Grape
import com.lumeserve.api.cellar.internal.core.domain.Grapes
import com.lumeserve.api.cellar.internal.core.domain.Producer
import com.lumeserve.api.cellar.internal.core.domain.Region
import com.lumeserve.api.cellar.internal.core.domain.Vintage
import com.lumeserve.api.cellar.internal.core.domain.Wine
import com.lumeserve.api.cellar.internal.core.domain.WineFacts
import com.lumeserve.api.cellar.internal.core.domain.WineStatus
import com.lumeserve.api.cellar.internal.core.domain.error.CellarErrors
import com.lumeserve.api.platform.error.Refused
import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.platform.persistence.Keyset
import com.lumeserve.api.platform.persistence.violates
import com.lumeserve.api.platform.web.Cursor
import com.lumeserve.api.platform.web.Page
import com.lumeserve.api.platform.web.PageRequest
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.ListingId
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.Table
import org.jooq.impl.DSL
import org.springframework.dao.DuplicateKeyException
import org.springframework.stereotype.Repository
import java.util.UUID
import com.lumeserve.api.cellar.internal.adapter.persistence.jooq.tables.records.WineRecord as WineRow

@Repository
class JooqWineRepository(
    private val db: DSLContext,
) : WineRepository {
    override fun find(
        account: AccountId,
        id: ListingId,
    ): Wine? {
        val row =
            db
                .selectFrom(WINE)
                .where(WINE.ACCOUNT_ID.eq(account.value))
                .and(WINE.ID.eq(id.value))
                .fetchOne() ?: return null
        return wineOf(row, Grapes.of(storedGrapes(row.accountId, row.id)))
    }

    override fun lock(
        account: AccountId,
        id: ListingId,
    ): Wine? {
        val row =
            db
                .selectFrom(WINE)
                .where(WINE.ACCOUNT_ID.eq(account.value))
                .and(WINE.ID.eq(id.value))
                .forUpdate()
                .fetchOne() ?: return null
        return wineOf(row, Grapes.of(storedGrapes(row.accountId, row.id)))
    }

    override fun page(
        account: AccountId,
        request: PageRequest,
        query: WineQuery,
    ): Page<Wine> {
        val paged = query.ids == null
        val after =
            request.after
                ?.takeIf { paged }
                ?.decode(SORT, filtersOf(query), BY_LIST_ORDER.sortValues)
        val grapes =
            DSL
                .array(
                    DSL
                        .select(WINE_GRAPE.GRAPE)
                        .from(WINE_GRAPE)
                        .where(WINE_GRAPE.ACCOUNT_ID.eq(WINE.ACCOUNT_ID))
                        .and(WINE_GRAPE.WINE_ID.eq(WINE.ID))
                        .orderBy(WINE_GRAPE.POSITION),
                ).`as`("grapes")
        val select =
            db
                .select(WINE.asterisk(), grapes)
                .from(WINE)
                .where(conditionOf(account, query))
                .and(BY_LIST_ORDER.after(after))
                .orderBy(BY_LIST_ORDER.order)
        val rows =
            (if (paged) select.limit(request.limit + 1) else select)
                .fetch { row -> wineOf(row.into(WINE), grapesOf(row.get(grapes))) }
        if (!paged) return Page(rows, next = null, total = null)
        val items = rows.take(request.limit)
        val next =
            items.lastOrNull()?.takeIf { rows.size > items.size }?.let { cursorAfter(it, query) }
        return Page(items, next, total = null)
    }

    override fun count(
        account: AccountId,
        query: WineQuery,
    ): Long = db.fetchCount(WINE, conditionOf(account, query)).toLong()

    override fun countPublished(
        account: AccountId,
        ids: List<ListingId>,
    ): Long =
        db
            .fetchCount(
                WINE,
                WINE.ACCOUNT_ID
                    .eq(account.value)
                    .and(WINE.STATUS.eq(WineStatus.PUBLISHED.name))
                    .and(WINE.ID.`in`(ids.map { it.value })),
            ).toLong()

    override fun insert(wine: Wine) {
        val facts = wine.facts
        db
            .insertInto(WINE)
            .set(WINE.ACCOUNT_ID, wine.account.value)
            .set(WINE.ID, wine.listing.value)
            .set(WINE.PRODUCER, facts.producer?.value)
            .set(WINE.REGION, facts.region?.value)
            .set(WINE.VINTAGE, facts.vintage?.year?.toShort())
            .set(WINE.ALCOHOL, facts.alcohol?.tenths?.toShort())
            .set(WINE.SHEET_KEY, wine.sheet?.value)
            .set(WINE.STATUS, wine.status.name)
            .set(WINE.CREATED_AT, wine.createdAt)
            .set(WINE.VERSION, wine.version)
            .execute()
        insertGrapes(wine)
    }

    override fun update(wine: Wine): Wine? {
        val facts = wine.facts
        val row =
            db
                .update(WINE)
                .set(WINE.PRODUCER, facts.producer?.value)
                .set(WINE.REGION, facts.region?.value)
                .set(WINE.VINTAGE, facts.vintage?.year?.toShort())
                .set(WINE.ALCOHOL, facts.alcohol?.tenths?.toShort())
                .set(WINE.SHEET_KEY, wine.sheet?.value)
                .set(WINE.STATUS, wine.status.name)
                .set(WINE.VERSION, WINE.VERSION.plus(1))
                .where(WINE.ACCOUNT_ID.eq(wine.account.value))
                .and(WINE.ID.eq(wine.listing.value))
                .and(WINE.VERSION.eq(wine.version))
                .returning()
                .fetchOne() ?: return null
        rewriteGrapes(wine)
        return wineOf(row, facts.grapes)
    }

    override fun delete(
        account: AccountId,
        id: ListingId,
        version: Long,
    ): Boolean =
        db
            .deleteFrom(WINE)
            .where(WINE.ACCOUNT_ID.eq(account.value))
            .and(WINE.ID.eq(id.value))
            .and(WINE.VERSION.eq(version))
            .execute() > 0

    override fun sheetKeys(account: AccountId): Set<FileKey> =
        db
            .select(WINE.SHEET_KEY)
            .from(WINE)
            .where(WINE.ACCOUNT_ID.eq(account.value))
            .and(WINE.SHEET_KEY.isNotNull)
            .fetch(WINE.SHEET_KEY)
            .map { FileKey(checkNotNull(it)) }
            .toSet()

    override fun findSame(
        account: AccountId,
        producer: Producer,
        vintage: Vintage?,
        except: ListingId?,
    ): List<ListingId> =
        db
            .select(WINE.ID)
            .from(WINE)
            .where(WINE.ACCOUNT_ID.eq(account.value))
            .and(WINE.PRODUCER.collate(PT_PRIMARY).eq(producer.value))
            .and(WINE.VINTAGE.isNotDistinctFrom(vintage?.year?.toShort()))
            .and(except?.let { WINE.ID.ne(it.value) } ?: DSL.noCondition())
            .orderBy(
                WINE.REGION
                    .collate(PT_PRIMARY)
                    .asc()
                    .nullsLast(),
                WINE.ID,
            ).fetch { (id) -> ListingId(checkNotNull(id)) }

    override fun producersAlike(
        account: AccountId,
        producer: Producer,
        others: List<Producer>,
    ): List<Int> {
        val other = DSL.field(DSL.name("producers", "producer"), String::class.java)
        val position = DSL.field(DSL.name("producers", "position"), Long::class.java)
        return db
            .select(position)
            .from(
                DSL
                    .unnest(others.map { it.value }.toTypedArray())
                    .withOrdinality()
                    .`as`("producers", "producer", "position"),
            ).where(other.collate(PT_PRIMARY).eq(producer.value))
            .orderBy(position)
            .fetch { (at) -> checkNotNull(at).toInt() - 1 }
    }

    override fun grapesAlike(
        account: AccountId,
        grapes: Grapes,
    ): Boolean {
        val grape = DSL.field(DSL.name("grapes", "grape"), String::class.java)
        val distinct =
            db
                .select(DSL.countDistinct(grape.collate(PT_PRIMARY)))
                .from(
                    DSL
                        .unnest(
                            grapes.values.map { it.value }.toTypedArray(),
                        ).`as`("grapes", "grape"),
                ).fetchSingle()
                .value1()
        return distinct < grapes.values.size
    }

    override fun suggest(
        account: AccountId,
        field: SuggestionField,
        prefix: String,
    ): List<String> =
        distinctValues(account, field, SUGGESTIONS) { value -> value.startsWith(prefix) }

    override fun filters(account: AccountId): WineFilters {
        fun published(field: SuggestionField): List<String> =
            distinctValues(account, field) { WINE.STATUS.eq(WineStatus.PUBLISHED.name) }
        return WineFilters(
            published(SuggestionField.PRODUCER),
            published(SuggestionField.REGION),
            published(SuggestionField.GRAPE),
        )
    }

    private fun distinctValues(
        account: AccountId,
        field: SuggestionField,
        limit: Int? = null,
        condition: (Field<String?>) -> Condition,
    ): List<String> {
        val (column, from) = sourceOf(account, field)
        val value = column.collate(PT_PRIMARY)
        val query =
            db
                .select(column)
                .distinctOn(value)
                .from(from)
                .where(WINE.ACCOUNT_ID.eq(account.value))
                .and(column.isNotNull)
                .and(condition(value))
                .orderBy(value, WINE.CREATED_AT.desc(), WINE.ID.desc())
        return (if (limit == null) query else query.limit(limit)).fetch(column).map(::checkNotNull)
    }

    private fun rewriteGrapes(wine: Wine) {
        val account = wine.account.value
        val id = wine.listing.value
        if (storedGrapes(account, id) == wine.facts.grapes.values) return
        db
            .deleteFrom(WINE_GRAPE)
            .where(WINE_GRAPE.ACCOUNT_ID.eq(account))
            .and(WINE_GRAPE.WINE_ID.eq(id))
            .execute()
        insertGrapes(wine)
    }

    private fun storedGrapes(
        account: UUID,
        id: UUID,
    ): List<Grape> =
        db
            .select(WINE_GRAPE.GRAPE)
            .from(WINE_GRAPE)
            .where(WINE_GRAPE.ACCOUNT_ID.eq(account))
            .and(WINE_GRAPE.WINE_ID.eq(id))
            .orderBy(WINE_GRAPE.POSITION)
            .fetch { (grape) -> Grape.of(grape) }

    private fun insertGrapes(wine: Wine) {
        try {
            wine.facts.grapes.values.forEachIndexed { position, grape ->
                db
                    .insertInto(WINE_GRAPE)
                    .set(WINE_GRAPE.ACCOUNT_ID, wine.account.value)
                    .set(WINE_GRAPE.WINE_ID, wine.listing.value)
                    .set(WINE_GRAPE.POSITION, position.toShort())
                    .set(WINE_GRAPE.GRAPE, grape.value)
                    .execute()
            }
        } catch (duplicate: DuplicateKeyException) {
            if (!duplicate.violates(GRAPE_KEY)) throw duplicate
            throw Refused(CellarErrors.GRAPES_DUPLICATE).apply { initCause(duplicate) }
        }
    }

    private fun conditionOf(
        account: AccountId,
        query: WineQuery,
    ): Condition =
        DSL.and(
            listOfNotNull(
                WINE.ACCOUNT_ID.eq(account.value),
                query.status?.let { WINE.STATUS.eq(it.name) },
                query.producer?.let { WINE.PRODUCER.collate(PT_PRIMARY).eq(it) },
                query.region?.let { WINE.REGION.collate(PT_PRIMARY).eq(it) },
                query.ids?.let { ids -> WINE.ID.`in`(ids.map { it.value }) },
                query.grape?.let { grape ->
                    DSL.exists(
                        DSL
                            .selectOne()
                            .from(WINE_GRAPE)
                            .where(WINE_GRAPE.ACCOUNT_ID.eq(WINE.ACCOUNT_ID))
                            .and(WINE_GRAPE.WINE_ID.eq(WINE.ID))
                            .and(WINE_GRAPE.GRAPE.collate(PT_PRIMARY).eq(grape)),
                    )
                },
            ),
        )

    private fun filtersOf(query: WineQuery): Map<String, String> =
        listOfNotNull(
            query.status?.let { "status" to it.name },
            query.producer?.let { "producer" to it },
            query.region?.let { "region" to it },
            query.grape?.let { "grape" to it },
        ).toMap()

    private fun cursorAfter(
        wine: Wine,
        query: WineQuery,
    ): Cursor {
        val facts = wine.facts
        return Cursor.encode(
            SORT,
            filtersOf(query),
            listOf(facts.producer?.value, facts.region?.value, facts.vintage?.year?.toString()),
            wine.listing.value,
        )
    }

    private fun grapesOf(grapes: Array<String?>?): Grapes =
        Grapes.of(grapes.orEmpty().map { Grape.of(checkNotNull(it)) })

    private fun wineOf(
        row: WineRow,
        grapes: Grapes,
    ): Wine =
        Wine(
            ListingId(row.id),
            AccountId(row.accountId),
            WineFacts(
                Producer.of(row.producer),
                Region.of(row.region),
                grapes,
                row.vintage?.let { Vintage.stored(it.toInt()) },
                row.alcohol?.let { Alcohol.of(it.toInt()) },
            ),
            row.sheetKey?.let(::FileKey),
            WineStatus.valueOf(row.status),
            row.createdAt,
            row.version,
        )

    companion object {
        const val GRAPE_KEY = "wine_grape_grape_key"
        private const val SORT = "producer-region-vintage"
        private const val SUGGESTIONS = 10
        private val PT_PRIMARY = DSL.collation(DSL.name("cellar", "pt_primary"))
        private val BY_LIST_ORDER =
            Keyset(
                listOf(
                    WINE.PRODUCER.collate(PT_PRIMARY),
                    WINE.REGION.collate(PT_PRIMARY),
                    WINE.VINTAGE,
                ),
                WINE.ID,
            )

        private fun sourceOf(
            account: AccountId,
            field: SuggestionField,
        ): Pair<Field<String?>, Table<*>> =
            when (field) {
                SuggestionField.PRODUCER -> {
                    WINE.PRODUCER to WINE
                }

                SuggestionField.REGION -> {
                    WINE.REGION to WINE
                }

                SuggestionField.GRAPE -> {
                    WINE_GRAPE.GRAPE to
                        WINE_GRAPE
                            .join(WINE)
                            .on(WINE.ACCOUNT_ID.eq(WINE_GRAPE.ACCOUNT_ID))
                            .and(WINE.ID.eq(WINE_GRAPE.WINE_ID))
                            .and(WINE_GRAPE.ACCOUNT_ID.eq(account.value))
                }
            }
    }
}
