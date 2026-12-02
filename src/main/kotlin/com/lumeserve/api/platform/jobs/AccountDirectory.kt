package com.lumeserve.api.platform.jobs

import com.lumeserve.api.shared.AccountId

interface AccountDirectory {
    fun openAccounts(): List<AccountId>
}
