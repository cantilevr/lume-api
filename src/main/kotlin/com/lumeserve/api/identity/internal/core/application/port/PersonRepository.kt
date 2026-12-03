package com.lumeserve.api.identity.internal.core.application.port

import com.lumeserve.api.identity.internal.core.domain.Person
import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.PersonId

interface PersonRepository {
    fun find(id: PersonId): Person?

    fun findByEmail(email: Email): Person?

    fun lock(id: PersonId): Person?

    fun lockByEmail(email: Email): Person?

    fun insert(person: Person)

    fun update(person: Person): Boolean
}
