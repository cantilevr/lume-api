package com.lumeserve.api.platform.security

import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Module

interface PermissionGate {
    fun allows(
        actor: Actor,
        account: AccountId?,
        permission: Permission,
    ): Boolean

    fun granted(
        actor: Actor,
        account: AccountId,
    ): Set<Permission>
}

interface ProductGate {
    fun hasProduct(
        account: AccountId,
        product: Module,
    ): Boolean
}

class DenyingPermissionGate : PermissionGate {
    override fun allows(
        actor: Actor,
        account: AccountId?,
        permission: Permission,
    ) = false

    override fun granted(
        actor: Actor,
        account: AccountId,
    ): Set<Permission> = emptySet()
}

class NoProductGate : ProductGate {
    override fun hasProduct(
        account: AccountId,
        product: Module,
    ) = false
}
