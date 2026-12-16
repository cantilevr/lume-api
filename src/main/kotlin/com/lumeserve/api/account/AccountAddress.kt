package com.lumeserve.api.account

import com.lumeserve.api.shared.AccountId

/** An account's public address, for a product's public index. */
data class AccountAddress(
    val account: AccountId,
    val address: String,
)
