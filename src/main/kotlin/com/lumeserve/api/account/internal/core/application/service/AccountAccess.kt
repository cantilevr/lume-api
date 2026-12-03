package com.lumeserve.api.account.internal.core.application.service

import com.lumeserve.api.account.internal.core.domain.Account
import com.lumeserve.api.platform.security.Actor
import com.lumeserve.api.platform.security.Permission
import com.lumeserve.api.platform.security.PermissionGate
import org.springframework.stereotype.Service

@Service
class AccountAccess(
    private val gate: PermissionGate,
) {
    fun permissionsOf(
        actor: Actor,
        account: Account,
    ): Set<Permission> =
        gate
            .granted(actor, account.id)
            .filter { !it.module.isProduct || it.module in account.products }
            .toSet()
}
