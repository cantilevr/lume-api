package com.lumeserve.api.platform.security

interface DeclaredPermissions {
    val roles: Set<Permission> get() = emptySet()
    val anonymous: Set<Permission> get() = emptySet()
    val person: Set<Permission> get() = emptySet()
    val admin: Set<Permission> get() = emptySet()
    val system: Set<Permission> get() = emptySet()
    val agents: Set<Permission> get() = emptySet()
}
