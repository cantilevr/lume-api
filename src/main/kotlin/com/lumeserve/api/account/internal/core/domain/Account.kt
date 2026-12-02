package com.lumeserve.api.account.internal.core.domain

import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Module
import java.time.Instant

class Account(
    val id: AccountId,
    val name: AccountName,
    val logo: FileKey?,
    val whatsapp: PhoneNumber?,
    products: Set<Module>,
    val openedAt: Instant,
    val version: Long,
) {
    private val loaded = products.toSet()
    private val productsOn = products.toMutableSet()

    val products: Set<Module> get() = productsOn.toSet()

    val turnedOn: Set<Module> get() = productsOn - loaded

    val turnedOff: Set<Module> get() = loaded - productsOn

    init {
        require(productsOn.all { it.isProduct }) { "Only products can be on: $productsOn" }
    }

    fun turnOn(product: Module): Boolean {
        require(product.isProduct) { "$product isn't a product" }
        return productsOn.add(product)
    }

    fun turnOff(product: Module): Boolean = productsOn.remove(product)

    companion object {
        fun open(
            id: AccountId,
            name: AccountName,
            now: Instant,
        ) = Account(id, name, logo = null, whatsapp = null, emptySet(), now, version = 0)
    }
}
