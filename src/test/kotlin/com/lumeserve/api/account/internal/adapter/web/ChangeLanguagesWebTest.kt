package com.lumeserve.api.account.internal.adapter.web

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.SessionBuilder
import com.lumeserve.api.identity.testing.TestPerson
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Languages
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import java.time.Clock

@Import(AccountFixtures::class, IdentityFixtures::class)
class ChangeLanguagesWebTest(
    client: RestTestClient,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val signedIn: SessionBuilder,
) : WebTest(client) {
    @Nested
    inner class `An owner` {
        @Test
        fun `sets the languages in order, answering 200 with the account, as getting it does`() {
            // given
            val account = accounts.anAccount()
            val owner = people.anOwner(account.id)

            // when
            val response =
                change(
                    owner,
                    account.id,
                    """{"version": ${account.version}, "languages": ["en", "pt"]}""",
                )

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.id")
                .isEqualTo(account.id.value.toString())
                .jsonPath("$.languages")
                .isEqualTo(listOf("en", "pt"))
                .jsonPath("$.permissions[?(@ == 'account:languages:change')]")
                .exists()
                .jsonPath("$.version")
                .isEqualTo(account.version + 1)
            client
                .get()
                .uri("/accounts/{accountId}", account.id.value)
                .headers(signedIn.signedIn(owner))
                .exchange()
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.languages")
                .isEqualTo(listOf("en", "pt"))
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `a person without the permission in the account answers 403`() {
            // given
            val account = accounts.anAccount()
            val stranger = people.anOwner(accounts.anAccount().id)

            // when
            val response =
                change(
                    stranger,
                    account.id,
                    """{"version": ${account.version}, "languages": ["en"]}""",
                )

            // then
            response.expectStatus().isForbidden
            accounts.load(account.id).languages shouldBe Languages.DEFAULT
        }

        @Test
        fun `a version that moved on answers 409 conflict stale`() {
            // given
            val account = accounts.anAccount()
            val owner = people.anOwner(account.id)

            // when
            val response =
                change(
                    owner,
                    account.id,
                    """{"version": ${account.version + 1}, "languages": ["en"]}""",
                )

            // then
            response
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("conflict.stale")
            accounts.load(account.id).languages.values shouldBe listOf(Language.PT)
        }

        @Test
        fun `an empty list is required`() {
            refusedOn("languages", "languages.required", "[]")
        }

        @Test
        fun `a language twice is a duplicate`() {
            refusedOn("languages", "languages.duplicate", """["pt", "pt"]""")
        }

        @Test
        fun `three of pt and en is a duplicate`() {
            refusedOn("languages", "languages.duplicate", """["pt", "en", "pt"]""")
        }

        @Test
        fun `a language other than pt or en is invalid, on its item`() {
            refusedOn("languages[1]", "language.invalid", """["pt", "fr"]""")
        }

        @Test
        fun `a blank language is invalid, on its item`() {
            refusedOn("languages[0]", "language.invalid", """[" "]""")
        }
    }

    private fun refusedOn(
        field: String,
        code: String,
        languages: String,
    ) {
        // given
        val account = accounts.anAccount()
        val owner = people.anOwner(account.id)

        // when
        val response =
            change(
                owner,
                account.id,
                """{"version": ${account.version}, "languages": $languages}""",
            )

        // then
        response
            .expectStatus()
            .isEqualTo(422)
            .expectBody()
            .jsonPath("$.code")
            .isEqualTo("request.invalid")
            .jsonPath("$.errors.length()")
            .isEqualTo(1)
            .jsonPath("$.errors[0].field")
            .isEqualTo(field)
            .jsonPath("$.errors[0].code")
            .isEqualTo(code)
        accounts.load(account.id).languages shouldBe Languages.DEFAULT
    }

    private fun change(
        person: TestPerson,
        account: AccountId,
        body: String,
    ): RestTestClient.ResponseSpec =
        client
            .put()
            .uri("/accounts/{accountId}/languages", account.value)
            .headers(signedIn.signedIn(person))
            .headers {
                it.set(
                    "Idempotency-Key",
                    CommandId.new(Clock.systemUTC()).value.toString(),
                )
            }.contentType(MediaType.APPLICATION_JSON)
            .body(body)
            .exchange()
}
