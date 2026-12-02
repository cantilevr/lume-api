package com.lumeserve.api.platform.security

import com.fasterxml.jackson.annotation.JsonIgnore
import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo
import com.lumeserve.api.shared.PersonId

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
@JsonSubTypes(
    JsonSubTypes.Type(AnonymousActor::class, name = "anonymous"),
    JsonSubTypes.Type(PersonActor::class, name = "person"),
    JsonSubTypes.Type(AdminActor::class, name = "admin"),
    JsonSubTypes.Type(SystemActor::class, name = "system"),
)
sealed interface Actor {
    @get:JsonIgnore
    val own: Set<Permission>
}

data object AnonymousActor : Actor {
    override val own: Set<Permission> = emptySet()
}

data class PersonActor(
    val person: PersonId,
    val session: SessionId,
) : Actor {
    override val own: Set<Permission> = emptySet()
}

data object AdminActor : Actor {
    override val own: Set<Permission> = emptySet()
}

data object SystemActor : Actor {
    override val own: Set<Permission> = emptySet()
}
