package com.lumeserve.api.account.internal.core.domain

import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.Module
import java.time.Instant

class Account(
    val id: AccountId,
    name: AccountName,
    logo: FileKey?,
    whatsapp: PhoneNumber?,
    products: Set<Module>,
    address: PublicAddress?,
    languages: Languages,
    val openedAt: Instant,
    val version: Long,
) {
    var name = name
        private set

    var logo = logo
        private set

    var whatsapp = whatsapp
        private set

    var address = address
        private set

    var languages = languages
        private set

    private val loadedLanguages = languages

    val removedLanguages: List<Language> get() = loadedLanguages.values - languages.values.toSet()

    private val loaded = products.toSet()
    private val productsOn = products.toMutableSet()

    val products: Set<Module> get() = productsOn.toSet()

    val turnedOn: Set<Module> get() = productsOn - loaded

    val turnedOff: Set<Module> get() = loaded - productsOn

    init {
        require(productsOn.all { it.isProduct }) { "Only products can be on: $productsOn" }
    }

    fun changeDetails(
        name: AccountName,
        whatsapp: PhoneNumber?,
    ): Boolean {
        if (name == this.name && whatsapp == this.whatsapp) return false
        this.name = name
        this.whatsapp = whatsapp
        return true
    }

    fun changeLogo(logo: FileKey): Boolean {
        if (logo == this.logo) return false
        this.logo = logo
        return true
    }

    fun removeLogo(): Boolean {
        if (logo == null) return false
        logo = null
        return true
    }

    fun claimAddress(address: PublicAddress): Boolean {
        if (address == this.address) return false
        this.address = address
        return true
    }

    fun changeLanguages(languages: Languages): Boolean {
        if (languages == this.languages) return false
        this.languages = languages
        return true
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
        ) = Account(
            id,
            name,
            logo = null,
            whatsapp = null,
            emptySet(),
            address = null,
            Languages.DEFAULT,
            now,
            version = 0,
        )
    }
}
