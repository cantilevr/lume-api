package com.lumeserve.api.identity.internal.adapter.persistence

import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.records.MembershipRecord
import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.references.MEMBERSHIP
import com.lumeserve.api.identity.internal.core.application.port.MembershipRepository
import com.lumeserve.api.identity.internal.core.domain.Membership
import com.lumeserve.api.identity.internal.core.domain.MembershipId
import com.lumeserve.api.identity.internal.core.domain.Role
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.PersonId
import org.jooq.DSLContext
import org.springframework.stereotype.Repository

@Repository
class JooqMembershipRepository(
    private val db: DSLContext,
) : MembershipRepository {
    override fun find(
        account: AccountId,
        person: PersonId,
    ): Membership? =
        db
            .selectFrom(MEMBERSHIP)
            .where(MEMBERSHIP.ACCOUNT_ID.eq(account.value))
            .and(MEMBERSHIP.PERSON_ID.eq(person.value))
            .fetchOne(::membershipOf)

    override fun ownedAccountOf(person: PersonId): AccountId? =
        db
            .select(MEMBERSHIP.ACCOUNT_ID)
            .from(MEMBERSHIP)
            .where(MEMBERSHIP.PERSON_ID.eq(person.value))
            .and(MEMBERSHIP.ROLE.eq(Role.OWNER.name))
            .fetchOne { (account) -> AccountId(checkNotNull(account)) }

    override fun accountsOf(person: PersonId): List<AccountId> =
        db
            .select(MEMBERSHIP.ACCOUNT_ID)
            .from(MEMBERSHIP)
            .where(MEMBERSHIP.PERSON_ID.eq(person.value))
            .orderBy(MEMBERSHIP.ACCOUNT_ID)
            .fetch { (account) -> AccountId(checkNotNull(account)) }

    override fun insert(membership: Membership) {
        db
            .insertInto(MEMBERSHIP)
            .set(MEMBERSHIP.ACCOUNT_ID, membership.account.value)
            .set(MEMBERSHIP.ID, membership.id.value)
            .set(MEMBERSHIP.PERSON_ID, membership.person.value)
            .set(MEMBERSHIP.ROLE, membership.role.name)
            .set(MEMBERSHIP.CREATED_AT, membership.createdAt)
            .set(MEMBERSHIP.VERSION, membership.version)
            .execute()
    }

    private fun membershipOf(row: MembershipRecord) =
        Membership(
            MembershipId(row.id),
            AccountId(row.accountId),
            PersonId(row.personId),
            Role.valueOf(row.role),
            row.createdAt,
            row.version,
        )
}
