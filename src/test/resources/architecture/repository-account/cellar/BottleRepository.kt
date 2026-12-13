package com.lumeserve.api.cellar.internal.core.application.port

import com.lumeserve.api.shared.AccountId
import java.util.UUID

interface BottleRepository {
    fun find(
        account: AccountId,
        id: UUID,
    ): Bottle?

    fun insert(bottle: Bottle)

    fun update(crate: Crate): Boolean

    fun page(request: String): List<Bottle>

    fun count(): Long
}

class Bottle(
    val id: UUID,
    val owner: AccountId,
)

class Crate(
    id: UUID,
    owner: AccountId,
) {
    val id: UUID = id
    val owner: AccountId = owner
}
