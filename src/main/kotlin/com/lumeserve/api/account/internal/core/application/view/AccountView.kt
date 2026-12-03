package com.lumeserve.api.account.internal.core.application.view

import com.lumeserve.api.account.internal.core.domain.Account
import com.lumeserve.api.platform.security.Permission
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Module

data class AccountView(
    val id: AccountId,
    val name: String,
    val logoUrl: String?,
    val whatsapp: String?,
    val products: Set<Module>,
    val permissions: Set<Permission>,
    val version: Long,
) {
    companion object {
        fun from(
            account: Account,
            logoUrl: String?,
            permissions: Set<Permission>,
        ) = AccountView(
            account.id,
            account.name.value,
            logoUrl,
            account.whatsapp?.international,
            account.products,
            permissions,
            account.version,
        )
    }
}
