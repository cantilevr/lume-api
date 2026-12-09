package com.lumeserve.api.notification.internal.adapter.templates

import com.lumeserve.api.notification.internal.core.domain.EmailKind
import com.lumeserve.api.shared.Language
import com.samskivert.mustache.MustacheException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

class MustacheEmailTemplatesTest {
    private val templates = MustacheEmailTemplates()
    private val link = "https://console.lumeserve.com/sign-in#token=abc123"
    private val href = "href=\"https://console.lumeserve.com/sign-in#token&#x3D;abc123\""
    private val values = mapOf("name" to "Ana", "accountName" to "Casa Ferreira", "link" to link)

    @Nested
    inner class Render {
        @ParameterizedTest
        @EnumSource(Language::class)
        fun `fills the sign-in email in each language`(language: Language) {
            // when
            val email = templates.render(EmailKind.SIGN_IN, language, values)

            // then
            email.subject shouldBe
                mapOf(
                    Language.PT to "O seu link para entrar no lume",
                    Language.EN to "Your link to sign in to lume",
                ).getValue(language)
            listOf(email.html, email.text).forEach {
                it shouldContain "Ana"
                it shouldNotContain "{{"
            }
            email.html shouldContain href
            email.text shouldContain link
        }

        @ParameterizedTest
        @EnumSource(Language::class)
        fun `fills the invite email in each language`(language: Language) {
            // when
            val email = templates.render(EmailKind.INVITE, language, values)

            // then
            email.subject shouldBe
                mapOf(
                    Language.PT to "Tem um convite para Casa Ferreira no lume",
                    Language.EN to "You're invited to Casa Ferreira on lume",
                ).getValue(language)
            listOf(email.html, email.text).forEach {
                it shouldContain "Ana"
                it shouldContain "Casa Ferreira"
                it shouldNotContain "{{"
            }
            email.html shouldContain href
            email.text shouldContain link
        }

        @Test
        fun `writes the html in the email's language`() {
            // when
            val pt = templates.render(EmailKind.SIGN_IN, Language.PT, values)
            val en = templates.render(EmailKind.SIGN_IN, Language.EN, values)

            // then
            Regex("""lang="([^"]*)"""").findAll(pt.html).map { it.groupValues[1] }.toSet() shouldBe
                setOf("pt-PT")
            pt.text shouldContain "Entrar no lume"
            pt.text shouldContain "Olá Ana, use este botão para entrar."
            Regex("""lang="([^"]*)"""").findAll(en.html).map { it.groupValues[1] }.toSet() shouldBe
                setOf("en-GB")
            en.text shouldContain "Sign in to lume"
            en.text shouldContain "Hi Ana, use this button to sign in."
        }

        @Test
        fun `escapes values in the html only`() {
            // given
            val named = values + ("accountName" to "Ferreira & <Filhos>")

            // when
            val email = templates.render(EmailKind.INVITE, Language.EN, named)

            // then
            email.html shouldContain "Ferreira &amp; &lt;Filhos&gt;"
            email.html shouldNotContain "<Filhos>"
            email.text shouldContain "Ferreira & <Filhos>"
            email.subject shouldBe "You're invited to Ferreira & <Filhos> on lume"
        }

        @Test
        fun `refuses a missing value`() {
            // when
            val missing =
                shouldThrow<MustacheException> {
                    templates.render(EmailKind.INVITE, Language.PT, values - "accountName")
                }

            // then
            missing.message shouldContain "accountName"
        }
    }
}
