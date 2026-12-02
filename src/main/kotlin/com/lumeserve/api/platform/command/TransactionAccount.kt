package com.lumeserve.api.platform.command

import com.lumeserve.api.shared.AccountId

sealed interface TransactionAccount {
    val setting: String?
    val admin: Boolean get() = false

    data class In(
        val account: AccountId,
    ) : TransactionAccount {
        override val setting: String get() = account.value.toString()
    }

    data object Outside : TransactionAccount {
        override val setting: String = "outside"
    }

    data object Every : TransactionAccount {
        override val setting: String = "outside"
        override val admin: Boolean = true
    }

    data object Unmarked : TransactionAccount {
        override val setting: String? = null
    }
}

class AccountHandover(
    private val account: TransactionAccount,
) {
    private var taken = false

    fun take(): TransactionAccount {
        if (taken) return TransactionAccount.Unmarked
        taken = true
        return account
    }

    companion object {
        val current: ScopedValue<AccountHandover> = ScopedValue.newInstance()
    }
}
