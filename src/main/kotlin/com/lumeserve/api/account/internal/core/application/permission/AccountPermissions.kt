package com.lumeserve.api.account.internal.core.application.permission

import com.lumeserve.api.platform.security.DeclaredPermissions
import com.lumeserve.api.platform.security.Permission
import com.lumeserve.api.shared.Module

object AccountPermissions : DeclaredPermissions {
    val OWNERS_INVITE = Permission(Module.ACCOUNT, "owners", "invite")
    val PRODUCTS_TURN_ON = Permission(Module.ACCOUNT, "products", "turn-on")
    val PRODUCTS_TURN_OFF = Permission(Module.ACCOUNT, "products", "turn-off")
    val ACCOUNTS_LIST = Permission(Module.ACCOUNT, "accounts", "list")
    val ACCOUNTS_LIST_MINE = Permission(Module.ACCOUNT, "accounts", "list-mine")
    val ACCOUNTS_VIEW = Permission(Module.ACCOUNT, "accounts", "view")
    val DETAILS_CHANGE = Permission(Module.ACCOUNT, "details", "change")
    val LOGO_UPLOAD = Permission(Module.ACCOUNT, "logo", "upload")
    val LOGO_CHANGE = Permission(Module.ACCOUNT, "logo", "change")
    val LOGO_REMOVE = Permission(Module.ACCOUNT, "logo", "remove")
    val LOGOS_SWEEP = Permission(Module.ACCOUNT, "logos", "sweep")
    val ADDRESS_CLAIM = Permission(Module.ACCOUNT, "address", "claim")
    val LANGUAGES_CHANGE = Permission(Module.ACCOUNT, "languages", "change")

    override val roles =
        setOf(
            ACCOUNTS_VIEW,
            DETAILS_CHANGE,
            LOGO_UPLOAD,
            LOGO_CHANGE,
            LOGO_REMOVE,
            ADDRESS_CLAIM,
            LANGUAGES_CHANGE,
        )
    override val person = setOf(ACCOUNTS_LIST_MINE)
    override val admin = setOf(OWNERS_INVITE, PRODUCTS_TURN_ON, PRODUCTS_TURN_OFF, ACCOUNTS_LIST)
    override val system = setOf(LOGOS_SWEEP)
    override val agents = setOf(ACCOUNTS_VIEW)
}
