package com.lumeserve.api.account.internal.adapter.web

import com.lumeserve.api.account.internal.core.domain.AccountName
import com.lumeserve.api.account.internal.core.domain.PhoneNumber
import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.SessionBuilder
import com.lumeserve.api.identity.testing.TestPerson
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.shared.AccountId
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import java.time.Clock

@Import(AccountFixtures::class, IdentityFixtures::class)
class ChangeAccountDetailsWebTest(
    client: RestTestClient,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val signedIn: SessionBuilder,
) : WebTest(client) {
    @Nested
    inner class `An owner` {
        @Test
        fun `changes the name and the WhatsApp, answering 200 with the account`() {
            // given
            val account = accounts.anAccount(name = AccountName.of("Tasca"))
            val owner = people.anOwner(account.id)

            // when
            val response =
                change(
                    owner,
                    account.id,
                    """{"version": ${account.version}, "name": " Casa Ferreira ", "whatsapp": "+351 912 345 678"}""",
                )

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.id")
                .isEqualTo(account.id.value.toString())
                .jsonPath("$.name")
                .isEqualTo("Casa Ferreira")
                .jsonPath("$.whatsapp")
                .isEqualTo("+351912345678")
                .jsonPath("$.permissions[?(@ == 'account:details:change')]")
                .exists()
                .jsonPath("$.version")
                .isEqualTo(account.version + 1)
        }

        @Test
        fun `removes the WhatsApp with null, as a merge patch, keeping the name`() {
            // given
            val account =
                accounts.anAccount(
                    name = AccountName.of("Tasca"),
                    whatsapp = PhoneNumber.of("+351912345678"),
                )
            val owner = people.anOwner(account.id)

            // when
            val response =
                change(
                    owner,
                    account.id,
                    """{"version": ${account.version}, "whatsapp": null}""",
                    MediaType("application", "merge-patch+json"),
                )

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.name")
                .isEqualTo("Tasca")
                .jsonPath("$.whatsapp")
                .isEqualTo(null)
            accounts.load(account.id).whatsapp shouldBe null
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `a version that moved on answers 409 conflict stale`() {
            // given
            val account = accounts.anAccount(name = AccountName.of("Tasca"))
            val owner = people.anOwner(account.id)

            // when
            val response =
                change(
                    owner,
                    account.id,
                    """{"version": ${account.version + 1}, "name": "Casa Ferreira"}""",
                )

            // then
            response
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("conflict.stale")
            accounts.load(account.id).name.value shouldBe "Tasca"
        }

        @Test
        fun `the same key with another WhatsApp is a reused id`() {
            // given
            val account = accounts.anAccount()
            val owner = people.anOwner(account.id)
            val key = CommandId.new(Clock.systemUTC()).value.toString()
            change(
                owner,
                account.id,
                """{"version": ${account.version}, "whatsapp": "+351912345678"}""",
                key = key,
            ).expectStatus().isOk

            // when
            val response =
                change(
                    owner,
                    account.id,
                    """{"version": ${account.version}, "whatsapp": "+351919999999"}""",
                    key = key,
                )

            // then
            response
                .expectStatus()
                .isEqualTo(422)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("command.id_reused")
        }

        @Test
        fun `a name over 80 characters is too long`() {
            refusedOn("name", "account.name.too_long", """"name": "${"a".repeat(81)}"""")
        }

        @Test
        fun `a null name is required`() {
            refusedOn("name", "account.name.required", """"name": null""")
        }

        @Test
        fun `a blank name is required`() {
            refusedOn("name", "account.name.required", """"name": "   """")
        }

        @Test
        fun `a WhatsApp not in international form is invalid`() {
            refusedOn("whatsapp", "account.whatsapp.invalid", """"whatsapp": "912 345 678"""")
        }
    }

    private fun refusedOn(
        field: String,
        code: String,
        body: String,
    ) {
        // given
        val account = accounts.anAccount()
        val owner = people.anOwner(account.id)

        // when
        val response = change(owner, account.id, """{"version": ${account.version}, $body}""")

        // then
        response
            .expectStatus()
            .isEqualTo(422)
            .expectBody()
            .jsonPath("$.code")
            .isEqualTo("request.invalid")
            .jsonPath("$.errors[0].field")
            .isEqualTo(field)
            .jsonPath("$.errors[0].code")
            .isEqualTo(code)
    }

    private fun change(
        person: TestPerson,
        account: AccountId,
        body: String,
        contentType: MediaType = MediaType.APPLICATION_JSON,
        key: String = CommandId.new(Clock.systemUTC()).value.toString(),
    ): RestTestClient.ResponseSpec =
        client
            .patch()
            .uri("/accounts/{accountId}", account.value)
            .headers(signedIn.signedIn(person))
            .headers { it.set("Idempotency-Key", key) }
            .contentType(contentType)
            .body(body)
            .exchange()
}
