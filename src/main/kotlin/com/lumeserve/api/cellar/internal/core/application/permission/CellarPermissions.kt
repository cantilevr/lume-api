package com.lumeserve.api.cellar.internal.core.application.permission

import com.lumeserve.api.platform.security.DeclaredPermissions
import com.lumeserve.api.platform.security.Permission
import com.lumeserve.api.shared.Module

object CellarPermissions : DeclaredPermissions {
    val WINES_ADD = Permission(Module.CELLAR, "wines", "add")
    val WINES_CHANGE = Permission(Module.CELLAR, "wines", "change")
    val WINES_REMOVE = Permission(Module.CELLAR, "wines", "remove")
    val WINES_PUBLISH = Permission(Module.CELLAR, "wines", "publish")
    val WINES_UNPUBLISH = Permission(Module.CELLAR, "wines", "unpublish")
    val WINES_UNPUBLISH_UNNAMED = Permission(Module.CELLAR, "wines", "unpublish-unnamed")
    val WINES_LIST = Permission(Module.CELLAR, "wines", "list")
    val WINES_VIEW = Permission(Module.CELLAR, "wines", "view")
    val PHOTOS_UPLOAD = Permission(Module.CELLAR, "photos", "upload")
    val PHOTOS_CHANGE = Permission(Module.CELLAR, "photos", "change")
    val PHOTOS_REMOVE = Permission(Module.CELLAR, "photos", "remove")
    val SHEETS_UPLOAD = Permission(Module.CELLAR, "sheets", "upload")
    val SHEETS_CHANGE = Permission(Module.CELLAR, "sheets", "change")
    val SHEETS_REMOVE = Permission(Module.CELLAR, "sheets", "remove")
    val FILES_SWEEP = Permission(Module.CELLAR, "files", "sweep")
    val SELLERS_LIST = Permission(Module.CELLAR, "sellers", "list")
    val SELLERS_VIEW = Permission(Module.CELLAR, "sellers", "view")
    val CATALOGUE_LIST = Permission(Module.CELLAR, "catalogue", "list")
    val CATALOGUE_VIEW = Permission(Module.CELLAR, "catalogue", "view")

    override val roles =
        setOf(
            WINES_ADD,
            WINES_CHANGE,
            WINES_REMOVE,
            WINES_PUBLISH,
            WINES_UNPUBLISH,
            WINES_LIST,
            WINES_VIEW,
            PHOTOS_UPLOAD,
            PHOTOS_CHANGE,
            PHOTOS_REMOVE,
            SHEETS_UPLOAD,
            SHEETS_CHANGE,
            SHEETS_REMOVE,
        )

    override val anonymous = setOf(SELLERS_LIST, SELLERS_VIEW, CATALOGUE_LIST, CATALOGUE_VIEW)

    override val system = setOf(FILES_SWEEP, WINES_UNPUBLISH_UNNAMED)

    override val agents =
        setOf(
            WINES_LIST,
            WINES_VIEW,
            WINES_ADD,
            WINES_CHANGE,
            WINES_PUBLISH,
            WINES_UNPUBLISH,
            WINES_REMOVE,
        )
}
