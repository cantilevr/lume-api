package com.lumeserve.api.identity.internal.core.domain

import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.Language
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.time.Instant

class PersonTest {
    private fun aPerson(language: Language) =
        Person.create(
            PersonName.of("Ana"),
            Email.of("ana@casa.pt"),
            language,
            Instant.parse("2026-12-03T10:00:00Z"),
        )

    @Test
    fun `changes to another language, and says it changed`() {
        // given
        val person = aPerson(Language.PT)

        // when
        val changed = person.changeLanguage(Language.EN)

        // then
        changed shouldBe true
        person.language shouldBe Language.EN
    }

    @Test
    fun `says nothing changed for the language it has`() {
        // given
        val person = aPerson(Language.PT)

        // when
        val changed = person.changeLanguage(Language.PT)

        // then
        changed shouldBe false
        person.language shouldBe Language.PT
    }
}
