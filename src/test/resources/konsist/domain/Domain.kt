package com.lumeserve.api.account.internal.core.domain

import com.lumeserve.api.account.internal.adapter.persistence.JooqAccountRepository
import com.lumeserve.api.account.internal.core.application.service.AccountStore
import com.lumeserve.api.shared.AccountId

class Account(val id: AccountId, val name: String)
