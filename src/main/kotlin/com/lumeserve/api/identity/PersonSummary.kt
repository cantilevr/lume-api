package com.lumeserve.api.identity

import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.PersonId

data class PersonSummary(
    val id: PersonId,
    val name: PersonName,
    val email: Email,
    val language: Language,
)
