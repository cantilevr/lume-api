package com.lumeserve.api.identity.internal.core.domain

import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.PersonId
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class Person(
    val id: PersonId,
    val name: PersonName,
    val email: Email,
    language: Language,
    val createdAt: Instant,
    val version: Long,
) {
    var language = language
        private set

    fun changeLanguage(language: Language): Boolean {
        if (language == this.language) return false
        this.language = language
        return true
    }

    companion object {
        fun create(
            name: PersonName,
            email: Email,
            language: Language,
            now: Instant,
        ) = Person(PersonId.new(Clock.fixed(now, ZoneOffset.UTC)), name, email, language, now, 0)
    }
}
