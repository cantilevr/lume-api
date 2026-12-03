package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.SessionBuilder
import com.lumeserve.api.identity.testing.TestPerson
import com.lumeserve.api.notification.testing.FakeEmailSender
import com.lumeserve.api.platform.event.eventually
import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.shared.Language
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import java.time.Duration

@Import(IdentityFixtures::class)
class MeWebTest(
    client: RestTestClient,
    private val people: PersonBuilder,
    private val signedIn: SessionBuilder,
    private val emails: FakeEmailSender,
    private val clock: TestClock,
) : WebTest(client) {
    @Nested
    inner class `Getting me` {
        @Test
        fun `answers 200 with the signed-in person`() {
            // given
            val person = people.aPerson(language = Language.EN)

            // when
            val response =
                client
                    .get()
                    .uri(ME)
                    .headers(signedIn.signedIn(person))
                    .exchange()

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .isMe(person, "en")
        }

        @Test
        fun `answers 401 without a session`() {
            // when
            val response = client.get().uri(ME).exchange()

            // then
            response
                .expectStatus()
                .isUnauthorized
                .expectBody()
                .jsonPath(
                    "$.code",
                ).isEqualTo("auth.required")
        }
    }

    @Nested
    inner class `Changing my language` {
        @Test
        fun `answers 200 with the new language`() {
            // given
            val person = people.aPerson(language = Language.PT)

            // when
            val response = change(person, """{"language": "en"}""")

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .isMe(person, "en")
        }

        @Test
        fun `answers 200 with the language as it was, when the body leaves it out`() {
            // given
            val person = people.aPerson(language = Language.EN)

            // when
            val response = change(person, "{}")

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .isMe(person, "en")
        }

        @Test
        fun `takes a merge patch`() {
            // given
            val person = people.aPerson(language = Language.PT)

            // when
            val response =
                client
                    .patch()
                    .uri(ME)
                    .headers(signedIn.signedIn(person))
                    .contentType(MediaType("application", "merge-patch+json"))
                    .body("""{"language": "en"}""")
                    .exchange()

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .isMe(person, "en")
        }

        @Test
        fun `answers 422 for a null language`() {
            // when
            val response = change(people.aPerson(), """{"language": null}""")

            // then
            response.isRefused("language", "language.required")
        }

        @Test
        fun `answers 422 for a language the API doesn't have`() {
            // when
            val response = change(people.aPerson(), """{"language": "fr"}""")

            // then
            response.isRefused("language", "language.invalid")
        }

        @Test
        fun `answers 422 for a field it doesn't know`() {
            // when
            val response = change(people.aPerson(), """{"name": "Ana"}""")

            // then
            response.isRefused("name", "request.field.unknown")
        }

        @Test
        fun `answers 401 without a session`() {
            // when
            val response =
                client
                    .patch()
                    .uri(ME)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("""{"language": "en"}""")
                    .exchange()

            // then
            response
                .expectStatus()
                .isUnauthorized
                .expectBody()
                .jsonPath(
                    "$.code",
                ).isEqualTo("auth.required")
        }
    }

    @Nested
    @Isolated
    inner class `Asking for a link after changing it` {
        @Test
        fun `the next email is in the new language`() {
            // given
            val person = people.aPerson(language = Language.PT)
            change(person, """{"language": "en"}""").expectStatus().isOk
            clock.advance(Duration.ofMinutes(1))

            // when
            requestSignInLink(person)

            // then
            eventually { emails.sentTo(person.person.email) shouldHaveSize 1 }
            emails.sentTo(person.person.email).single().subject shouldBe
                "Your link to sign in to lume"
        }
    }

    private fun change(
        person: TestPerson,
        body: String,
    ): RestTestClient.ResponseSpec =
        client
            .patch()
            .uri(ME)
            .headers(signedIn.signedIn(person))
            .contentType(MediaType.APPLICATION_JSON)
            .body(body)
            .exchange()

    private fun requestSignInLink(person: TestPerson) {
        client
            .post()
            .uri("/identity/sign-in-links")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email": "${person.person.email.value}"}""")
            .exchange()
            .expectStatus()
            .isAccepted
    }

    private fun RestTestClient.BodyContentSpec.isMe(
        person: TestPerson,
        language: String,
    ): RestTestClient.BodyContentSpec =
        jsonPath("$.id")
            .isEqualTo(
                person.person.id.value
                    .toString(),
            ).jsonPath("$.name")
            .isEqualTo(person.person.name.value)
            .jsonPath("$.email")
            .isEqualTo(person.person.email.value)
            .jsonPath("$.language")
            .isEqualTo(language)

    private fun RestTestClient.ResponseSpec.isRefused(
        field: String,
        code: String,
    ) {
        expectStatus()
            .isEqualTo(422)
            .expectBody()
            .jsonPath("$.code")
            .isEqualTo("request.invalid")
            .jsonPath("$.errors[0].field")
            .isEqualTo(field)
            .jsonPath("$.errors[0].code")
            .isEqualTo(code)
    }

    private companion object {
        const val ME = "/identity/me"
    }
}
