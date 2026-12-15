package com.lumeserve.api.cellar.internal.core.application.service

import com.lumeserve.api.account.AccountSummary
import com.lumeserve.api.shared.AccountId

data class Seller(
    val account: AccountId,
    val details: AccountSummary,
)
