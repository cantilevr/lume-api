package com.lumeserve.api.account.internal.core.application.port

import com.lumeserve.api.account.internal.core.domain.Account
import com.lumeserve.api.shared.AccountId

interface AccountRepository {
    fun find(id: AccountId): Account?

    fun ids(): List<AccountId>

    fun insert(account: Account)
}
