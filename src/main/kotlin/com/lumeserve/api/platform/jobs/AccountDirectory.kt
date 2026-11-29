package com.lumeserve.api.platform.jobs

import com.lumeserve.api.shared.AccountId

interface AccountDirectory {
    fun openAccounts(): List<AccountId>
}

class NoAccountDirectory : AccountDirectory {
    override fun openAccounts(): List<AccountId> = emptyList()
}
