package com.lumeserve.api.identity.internal.core.application.view

import com.lumeserve.api.identity.internal.core.domain.Person
import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.PersonId

data class MeView(
    val id: PersonId,
    val name: String,
    val email: Email,
    val language: Language,
) {
    companion object {
        fun from(person: Person) =
            MeView(person.id, person.name.value, person.email, person.language)
    }
}
