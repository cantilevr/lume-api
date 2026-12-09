package com.lumeserve.api.shared

enum class Module(
    val isProduct: Boolean,
) {
    ACCOUNT(isProduct = false),
    IDENTITY(isProduct = false),
    NOTIFICATION(isProduct = false),
    LISTING(isProduct = false),
    TEAM(isProduct = true),
    MENU(isProduct = true),
    CELLAR(isProduct = true),
    FLOOR(isProduct = true),
    RESERVATIONS(isProduct = true),
    ORDERS(isProduct = true),
    KITCHEN(isProduct = true),
    PAYMENTS(isProduct = true),
    INVOICING(isProduct = true),
    STOCK(isProduct = true),
    CRM(isProduct = true),
    DELIVERY(isProduct = true),
    ANALYTICS(isProduct = true),
    RESTAURANT_APPS(isProduct = true),
    ;

    val key: String = name.lowercase().replace('_', '-')

    companion object {
        fun ofKey(key: String): Module? = entries.firstOrNull { it.key == key }
    }
}
