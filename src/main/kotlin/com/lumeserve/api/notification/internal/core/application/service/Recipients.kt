package com.lumeserve.api.notification.internal.core.application.service

import com.lumeserve.api.account.AccountApi
import com.lumeserve.api.identity.IdentityApi
import com.lumeserve.api.identity.PersonSummary
import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.platform.command.OutsideAccount
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.PersonId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class Recipients(
    private val identity: IdentityApi,
    private val accounts: AccountApi,
) {
    @Transactional(readOnly = true)
    @OutsideAccount
    fun person(id: PersonId): PersonSummary = identity.person(id)

    @Transactional(readOnly = true)
    fun accountName(
        @InAccount account: AccountId,
    ): String = accounts.get(account).name
}
