package com.lumeserve.api.platform.persistence

import com.lumeserve.api.shared.AccountId
import java.util.UUID

interface ChangeHistory {
    fun erase(
        account: AccountId,
        table: String,
        ids: Collection<UUID>,
    ): Int
}
