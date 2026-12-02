package com.lumeserve.api.platform.security

object AdminCalls {
    const val PREFIX = "/admin"
    const val PATHS = "$PREFIX/**"
    const val KEY_HEADER = "X-Api-Key"

    fun isAdmin(path: String): Boolean = path == PREFIX || path.startsWith("$PREFIX/")
}
