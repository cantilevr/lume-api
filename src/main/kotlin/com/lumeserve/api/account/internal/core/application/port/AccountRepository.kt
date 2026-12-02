package com.lumeserve.api.account.internal.core.application.port

import com.lumeserve.api.account.internal.core.domain.Account
import com.lumeserve.api.shared.AccountId
import java.time.Instant

interface AccountRepository {
    fun find(id: AccountId): Account?

    fun lock(id: AccountId): Account?

    fun ids(): List<AccountId>

    fun insert(account: Account)

    fun update(
        account: Account,
        now: Instant,
    ): Boolean
}
