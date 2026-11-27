package com.lumeserve.api.account.internal.adapter.persistence

import com.lumeserve.api.account.internal.adapter.persistence.jooq.tables.Accounts
import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.People

class JooqAccountRepository(val accounts: Accounts, val people: People)
