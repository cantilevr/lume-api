package com.lumeserve.api.listing.internal.core.application.permission

import com.lumeserve.api.platform.security.DeclaredPermissions
import com.lumeserve.api.platform.security.Permission
import com.lumeserve.api.shared.Module

object ListingPermissions : DeclaredPermissions {
    val PHOTOS_SWEEP = Permission(Module.LISTING, "photos", "sweep")

    override val system = setOf(PHOTOS_SWEEP)
}
