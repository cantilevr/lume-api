package com.lumeserve.api.platform.security

import com.lumeserve.api.shared.PersonId

sealed interface Actor {
    val kind: String
    val own: Set<Permission>
}

data object AnonymousActor : Actor {
    override val kind: String = "anonymous"
    override val own: Set<Permission> = emptySet()
}

data class PersonActor(
    val person: PersonId,
    val session: SessionId,
) : Actor {
    override val kind: String = "person"
    override val own: Set<Permission> = emptySet()
}

data object AdminActor : Actor {
    override val kind: String = "admin"
    override val own: Set<Permission> = emptySet()
}

data object SystemActor : Actor {
    override val kind: String = "system"
    override val own: Set<Permission> = emptySet()
}
