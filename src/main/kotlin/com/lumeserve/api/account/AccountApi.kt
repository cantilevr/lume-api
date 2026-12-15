package com.lumeserve.api.account

import com.lumeserve.api.shared.AccountId

interface AccountApi {
    fun get(accountId: AccountId): AccountSummary

    /** The account with this public address, as typed in a link; none for an invalid one. */
    fun byAddress(address: String): AccountId?
}
