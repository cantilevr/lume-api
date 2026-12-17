package com.lumeserve.api.account

import com.lumeserve.api.shared.AccountId

data class AccountAddress(
    val account: AccountId,
    val address: String,
)
