package com.lumeserve.api.cellar.internal.adapter.persistence

import com.lumeserve.api.cellar.internal.adapter.persistence.jooq.tables.references.WINE
import com.lumeserve.api.cellar.internal.adapter.persistence.jooq.tables.references.WINE_GRAPE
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
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.ListingId
import org.jooq.DSLContext
import org.springframework.dao.DuplicateKeyException
import org.springframework.stereotype.Repository
import java.time.Clock
import java.time.Year
import com.lumeserve.api.cellar.internal.adapter.persistence.jooq.tables.records.WineRecord as WineRow

@Repository
class JooqWineRepository(
    private val db: DSLContext,
    private val clock: Clock,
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
        val grapes =
            db
                .select(WINE_GRAPE.GRAPE)
                .from(WINE_GRAPE)
                .where(WINE_GRAPE.ACCOUNT_ID.eq(account.value))
                .and(WINE_GRAPE.WINE_ID.eq(id.value))
                .orderBy(WINE_GRAPE.POSITION)
                .fetch { (grape) -> Grape.of(grape) }
        return wineOf(row, Grapes.of(grapes))
    }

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
            .set(WINE.STATUS, wine.status.name)
            .set(WINE.CREATED_AT, wine.createdAt)
            .set(WINE.VERSION, wine.version)
            .execute()
        insertGrapes(wine)
    }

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
            if (duplicate.mostSpecificCause.message?.contains("\"$GRAPE_KEY\"") != true) {
                throw duplicate
            }
            throw Refused(CellarErrors.GRAPES_DUPLICATE).apply { initCause(duplicate) }
        }
    }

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
                row.vintage?.let { Vintage.of(it.toInt(), Year.now(clock)) },
                row.alcohol?.let { Alcohol.of(it.toInt()) },
            ),
            WineStatus.valueOf(row.status),
            row.createdAt,
            row.version,
        )

    companion object {
        const val GRAPE_KEY = "wine_grape_grape_key"
    }
}
