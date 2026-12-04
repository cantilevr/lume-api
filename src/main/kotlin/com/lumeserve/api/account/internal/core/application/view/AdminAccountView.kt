package com.lumeserve.api.account.internal.core.application.view

import com.lumeserve.api.account.internal.core.domain.Account
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.Module
import java.time.Instant

data class AdminAccountView(
    val id: AccountId,
    val name: String,
    val owners: List<Email>,
    val products: Set<Module>,
    val openedAt: Instant,
) {
    companion object {
        fun from(
            account: Account,
            owners: List<Email>,
        ) = AdminAccountView(
            account.id,
            account.name.value,
            owners,
            account.products,
            account.openedAt,
        )
    }
}
