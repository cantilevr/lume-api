package com.lumeserve.api.identity.internal.core.domain

import com.lumeserve.api.platform.security.Permission
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.PersonId
import com.lumeserve.api.shared.UuidV7
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

@JvmInline
value class MembershipId(
    val value: UUID,
) {
    override fun toString() = "membership:$value"
}

enum class Role {
    OWNER {
        override fun grants(permission: Permission) = true
    },
    ;

    abstract fun grants(permission: Permission): Boolean
}

class Membership(
    val id: MembershipId,
    val account: AccountId,
    val person: PersonId,
    val role: Role,
    val createdAt: Instant,
    val version: Long,
) {
    companion object {
        fun owner(
            account: AccountId,
            person: PersonId,
            now: Instant,
        ) = Membership(
            MembershipId(UuidV7.next(Clock.fixed(now, ZoneOffset.UTC))),
            account,
            person,
            Role.OWNER,
            now,
            0,
        )
    }
}
