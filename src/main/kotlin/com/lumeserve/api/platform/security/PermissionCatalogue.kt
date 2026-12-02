package com.lumeserve.api.platform.security

import org.springframework.stereotype.Component

@Component
class PermissionCatalogue(
    modules: List<DeclaredPermissions>,
) {
    val roles: Set<Permission> = modules.flatMap { it.roles }.toSet()

    private val anonymous = modules.flatMap { it.anonymous }.toSet()
    private val person = modules.flatMap { it.person }.toSet()
    private val admin = modules.flatMap { it.admin }.toSet()
    private val system = modules.flatMap { it.system }.toSet()

    init {
        val heldByBoth = roles.intersect(person + admin + system).map { it.key }.sorted()
        check(
            heldByBoth.isEmpty(),
        ) { "No role holds a person, admin or system permission: $heldByBoth" }
    }

    fun own(actor: Actor): Set<Permission> =
        when (actor) {
            AnonymousActor -> anonymous
            is PersonActor -> person
            AdminActor -> admin
            SystemActor -> system
        }
}
