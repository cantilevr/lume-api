package com.lumeserve.api.platform.command

import com.lumeserve.api.shared.AccountId

sealed interface TransactionAccount {
    val setting: String

    data class In(
        val account: AccountId,
    ) : TransactionAccount {
        override val setting: String get() = account.value.toString()
    }

    data object Outside : TransactionAccount {
        override val setting: String = "outside"
    }

    companion object {
        val next: ScopedValue<TransactionAccount> = ScopedValue.newInstance()
    }
}
