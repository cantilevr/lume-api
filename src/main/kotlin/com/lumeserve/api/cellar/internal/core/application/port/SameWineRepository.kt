package com.lumeserve.api.cellar.internal.core.application.port

import com.lumeserve.api.cellar.internal.core.domain.Producer
import com.lumeserve.api.cellar.internal.core.domain.Vintage
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.ListingId

interface SameWineRepository {
    fun findSame(
        account: AccountId,
        producer: Producer,
        vintage: Vintage?,
        except: ListingId?,
    ): List<ListingId>
}
