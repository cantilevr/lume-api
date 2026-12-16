package com.lumeserve.api.cellar.internal.adapter.persistence

import com.lumeserve.api.cellar.internal.adapter.persistence.jooq.tables.references.WINE
import com.lumeserve.api.cellar.internal.core.application.port.SellerRepository
import com.lumeserve.api.cellar.internal.core.domain.WineStatus
import com.lumeserve.api.shared.AccountId
import org.jooq.DSLContext
import org.springframework.stereotype.Repository

@Repository
class JooqSellerRepository(
    private val db: DSLContext,
) : SellerRepository {
    override fun withPublished(accounts: Set<AccountId>): Set<AccountId> {
        if (accounts.isEmpty()) return emptySet()
        return db
            .selectDistinct(WINE.ACCOUNT_ID)
            .from(WINE)
            .where(WINE.ACCOUNT_ID.`in`(accounts.map { it.value }))
            .and(WINE.STATUS.eq(WineStatus.PUBLISHED.name))
            .fetchSet { (account) -> AccountId(checkNotNull(account)) }
    }
}
