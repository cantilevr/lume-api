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

    val declared: Set<Permission> = roles + anonymous + person + admin + system

    val heldOutsideAccounts: Set<Permission> = person + anonymous

    val openToAgents: Set<Permission> = modules.flatMap { it.agents }.toSet()

    init {
        val heldByBoth = roles.intersect(person + admin + system).map { it.key }.sorted()
        check(heldByBoth.isEmpty()) { "Also held by a person, admin or system: $heldByBoth" }
        val noRoles = (openToAgents - roles).map { it.key }.sorted()
        check(noRoles.isEmpty()) { "Open to agents but no role permission: $noRoles" }
    }

    fun own(actor: Actor): Set<Permission> =
        when (actor) {
            AnonymousActor -> anonymous
            is PersonActor -> heldOutsideAccounts
            is AgentActor -> emptySet()
            AdminActor -> admin
            SystemActor -> system
        }
}
