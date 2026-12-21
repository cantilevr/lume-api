package com.lumeserve.api.cellar.internal.adapter.persistence

import com.lumeserve.api.cellar.internal.adapter.persistence.JooqWineRepository.Companion.PT_PRIMARY
import com.lumeserve.api.cellar.internal.adapter.persistence.jooq.tables.references.WINE
import com.lumeserve.api.cellar.internal.core.application.port.SameWineRepository
import com.lumeserve.api.cellar.internal.core.domain.Producer
import com.lumeserve.api.cellar.internal.core.domain.Vintage
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.ListingId
import org.jooq.DSLContext
import org.jooq.impl.DSL
import org.springframework.stereotype.Repository

@Repository
class JooqSameWineRepository(
    private val db: DSLContext,
) : SameWineRepository {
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
}
