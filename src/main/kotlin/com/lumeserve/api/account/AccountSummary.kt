package com.lumeserve.api.account

import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.Module

data class AccountSummary(
    val id: AccountId,
    val name: String,
    val logoUrl: String?,
    val whatsapp: String?,
    val products: Set<Module>,
    val languages: Languages,
)
