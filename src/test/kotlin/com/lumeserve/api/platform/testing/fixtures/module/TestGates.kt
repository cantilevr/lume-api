package com.lumeserve.api.platform.testing.fixtures.module

import com.lumeserve.api.platform.security.Actor
import com.lumeserve.api.platform.security.Permission
import com.lumeserve.api.platform.security.PermissionGate
import com.lumeserve.api.platform.security.ProductGate
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Module
import org.springframework.boot.test.context.TestComponent
import org.springframework.context.annotation.Primary
import java.util.concurrent.ConcurrentHashMap

@TestComponent
@Primary
class TestGates :
    PermissionGate,
    ProductGate {
    private val grants = ConcurrentHashMap.newKeySet<Grant>()
    private val products = ConcurrentHashMap.newKeySet<Pair<AccountId, Module>>()

    fun grant(
        actor: Actor,
        account: AccountId?,
        permission: Permission,
    ) {
        grants.add(Grant(actor, account, permission))
    }

    fun turnOn(
        account: AccountId,
        product: Module,
    ) {
        products.add(account to product)
    }

    override fun allows(
        actor: Actor,
        account: AccountId?,
        permission: Permission,
    ) = Grant(actor, account, permission) in grants

    override fun granted(
        actor: Actor,
        account: AccountId,
    ): Set<Permission> =
        grants.filter { it.actor == actor && it.account == account }.map { it.permission }.toSet()

    override fun hasProduct(
        account: AccountId,
        product: Module,
    ) = (account to product) in products

    private data class Grant(
        val actor: Actor,
        val account: AccountId?,
        val permission: Permission,
    )
}
