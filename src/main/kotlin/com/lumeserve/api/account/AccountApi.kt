package com.lumeserve.api.account

import com.lumeserve.api.shared.AccountId

interface AccountApi {
    fun get(accountId: AccountId): AccountSummary
}
