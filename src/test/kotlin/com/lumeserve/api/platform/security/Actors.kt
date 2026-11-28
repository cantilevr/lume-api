package com.lumeserve.api.platform.security

import com.lumeserve.api.shared.PersonId
import java.util.UUID

object Actors {
    @JvmStatic
    fun all(): List<Actor> =
        listOf(
            AnonymousActor,
            PersonActor(PersonId(UUID.randomUUID()), SessionId(UUID.randomUUID())),
            AdminActor,
            SystemActor,
        )
}
