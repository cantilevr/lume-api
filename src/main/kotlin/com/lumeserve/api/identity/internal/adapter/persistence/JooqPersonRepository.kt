package com.lumeserve.api.identity.internal.adapter.persistence

import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.records.PersonRecord
import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.references.PERSON
import com.lumeserve.api.identity.internal.core.application.port.PersonRepository
import com.lumeserve.api.identity.internal.core.domain.Person
import com.lumeserve.api.identity.internal.core.domain.PersonName
import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.PersonId
import org.jooq.DSLContext
import org.springframework.stereotype.Repository

@Repository
class JooqPersonRepository(
    private val db: DSLContext,
) : PersonRepository {
    override fun find(id: PersonId): Person? =
        db.selectFrom(PERSON).where(PERSON.ID.eq(id.value)).fetchOne(::personOf)

    override fun findByEmail(email: Email): Person? =
        db.selectFrom(PERSON).where(PERSON.EMAIL.eq(email.value)).fetchOne(::personOf)

    override fun lock(id: PersonId): Person? =
        db
            .selectFrom(PERSON)
            .where(PERSON.ID.eq(id.value))
            .forUpdate()
            .fetchOne(::personOf)

    override fun lockByEmail(email: Email): Person? =
        db
            .selectFrom(PERSON)
            .where(PERSON.EMAIL.eq(email.value))
            .forUpdate()
            .fetchOne(::personOf)

    override fun insert(person: Person) {
        db
            .insertInto(PERSON)
            .set(PERSON.ID, person.id.value)
            .set(PERSON.NAME, person.name.value)
            .set(PERSON.EMAIL, person.email.value)
            .set(PERSON.LANGUAGE, person.language.key)
            .set(PERSON.CREATED_AT, person.createdAt)
            .set(PERSON.VERSION, person.version)
            .execute()
    }

    override fun update(person: Person): Boolean =
        db
            .update(PERSON)
            .set(PERSON.LANGUAGE, person.language.key)
            .set(PERSON.VERSION, person.version + 1)
            .where(PERSON.ID.eq(person.id.value))
            .and(PERSON.VERSION.eq(person.version))
            .execute() == 1

    private fun personOf(row: PersonRecord) =
        Person(
            PersonId(row.id),
            PersonName.of(row.name),
            Email.of(row.email),
            Language.of(row.language),
            row.createdAt,
            row.version,
        )
}
