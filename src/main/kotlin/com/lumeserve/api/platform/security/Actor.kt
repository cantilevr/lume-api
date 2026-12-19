package com.lumeserve.api.platform.security

import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.PersonId

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
@JsonSubTypes(
    JsonSubTypes.Type(AnonymousActor::class, name = "anonymous"),
    JsonSubTypes.Type(PersonActor::class, name = "person"),
    JsonSubTypes.Type(AgentActor::class, name = "agent"),
    JsonSubTypes.Type(AdminActor::class, name = "admin"),
    JsonSubTypes.Type(SystemActor::class, name = "system"),
)
sealed interface Actor

data object AnonymousActor : Actor

data class PersonActor(
    val person: PersonId,
    val session: SessionId,
) : Actor

data class AgentActor(
    val person: PersonId,
    val account: AccountId,
    val connection: ConnectionId,
    val client: OAuthClientId,
) : Actor

data object AdminActor : Actor

data object SystemActor : Actor
