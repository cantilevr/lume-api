package com.lumeserve.api.platform.security

import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.PersonId
import java.util.UUID

object Actors {
    @JvmStatic
    fun all(): List<Actor> =
        listOf(
            AnonymousActor,
            PersonActor(PersonId(UUID.randomUUID()), SessionId(UUID.randomUUID())),
            anAgent(AccountId(UUID.randomUUID())),
            AdminActor,
            SystemActor,
        )
}

fun anAgent(account: AccountId) =
    AgentActor(
        PersonId(UUID.randomUUID()),
        account,
        ConnectionId(UUID.randomUUID()),
        OAuthClientId(UUID.randomUUID()),
    )
