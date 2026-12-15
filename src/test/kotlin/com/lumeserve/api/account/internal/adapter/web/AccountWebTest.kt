package com.lumeserve.api.account.internal.adapter.web

import com.lumeserve.api.account.internal.core.domain.AccountName
import com.lumeserve.api.account.internal.core.domain.PublicAddress
import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.SessionBuilder
import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.platform.web.PageResponse
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.Module
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.expectBody
import java.util.UUID

@Import(AccountFixtures::class, IdentityFixtures::class)
class AccountWebTest(
    client: RestTestClient,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val signedIn: SessionBuilder,
) : WebTest(client) {
    @Nested
    inner class `Listing my accounts` {
        @Test
        fun `answers 200 with a page of the person's accounts`() {
            // given
            val account =
                accounts.anAccount(
                    name = AccountName.of("Casa Ferreira"),
                    products = setOf(Module.MENU),
                )
            val owner = people.anOwner(account.id)

            // when
            val response =
                client
                    .get()
                    .uri("/accounts?limit=1")
                    .headers(signedIn.signedIn(owner))
                    .exchange()

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.items.length()")
                .isEqualTo(1)
                .jsonPath("$.items[0].id")
                .isEqualTo(account.id.value.toString())
                .jsonPath("$.items[0].name")
                .isEqualTo("Casa Ferreira")
                .jsonPath("$.items[0].logoUrl")
                .isEqualTo(null)
                .jsonPath("$.items[0].whatsapp")
                .isEqualTo(null)
                .jsonPath("$.items[0].address")
                .isEqualTo(null)
                .jsonPath("$.items[0].products[0]")
                .isEqualTo("menu")
                .jsonPath("$.items[0].permissions[?(@ == 'account:accounts:view')]")
                .exists()
                .jsonPath("$.items[0].version")
                .isEqualTo(account.version)
                .jsonPath("$.next")
                .isEmpty
                .jsonPath("$.total")
                .isEmpty
        }

        @Test
        fun `continues after the cursor it answered as next`() {
            // given
            val person = people.aPerson()
            val first = accounts.anAccount(name = AccountName.of("Adega"))
            val second = accounts.anAccount(name = AccountName.of("Bistrô"))
            listOf(first, second).forEach { people.makeOwner(it.id, person) }
            val session = signedIn.signedIn(person)
            val next =
                client
                    .get()
                    .uri("/accounts?limit=1")
                    .headers(session)
                    .exchange()
                    .expectBody<PageResponse<AccountResponse>>()
                    .returnResult()
                    .responseBody
                    ?.next

            // when
            val response =
                client
                    .get()
                    .uri {
                        it
                            .path(
                                "/accounts",
                            ).queryParam("limit", 1)
                            .queryParam("after", checkNotNull(next))
                            .build()
                    }.headers(session)
                    .exchange()

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.items[0].id")
                .isEqualTo(second.id.value.toString())
                .jsonPath("$.next")
                .isEqualTo(null)
        }

        @Test
        fun `answers 422 on limit for a limit over 200`() {
            // given
            val owner = people.anOwner(accounts.anAccount().id)

            // when
            val response =
                client
                    .get()
                    .uri("/accounts?limit=201")
                    .headers(signedIn.signedIn(owner))
                    .exchange()

            // then
            response
                .expectStatus()
                .isEqualTo(422)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("request.invalid")
                .jsonPath("$.errors[0].field")
                .isEqualTo("limit")
                .jsonPath("$.errors[0].code")
                .isEqualTo("paging.limit.invalid")
        }

        @Test
        fun `answers 422 on after for a damaged cursor`() {
            // given
            val owner = people.anOwner(accounts.anAccount().id)

            // when
            val response =
                client
                    .get()
                    .uri("/accounts?after=damaged")
                    .headers(signedIn.signedIn(owner))
                    .exchange()

            // then
            response
                .expectStatus()
                .isEqualTo(422)
                .expectBody()
                .jsonPath("$.errors[0].field")
                .isEqualTo("after")
                .jsonPath("$.errors[0].code")
                .isEqualTo("paging.cursor.invalid")
        }

        @Test
        fun `answers 401 without a session`() {
            // when
            val response = client.get().uri("/accounts").exchange()

            // then
            response
                .expectStatus()
                .isUnauthorized
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("auth.required")
        }
    }

    @Nested
    inner class `Getting an account` {
        @Test
        fun `answers 200 with the account`() {
            // given
            val address = PublicAddress.of("casa-ferreira-${UUID.randomUUID().toString().take(8)}")
            val account =
                accounts.anAccount(
                    name = AccountName.of("Casa Ferreira"),
                    address = address,
                    languages = Languages.of(listOf(Language.EN, Language.PT)),
                )
            val owner = people.anOwner(account.id)

            // when
            val response =
                client
                    .get()
                    .uri("/accounts/{id}", account.id.value)
                    .headers(signedIn.signedIn(owner))
                    .exchange()

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.id")
                .isEqualTo(account.id.value.toString())
                .jsonPath("$.name")
                .isEqualTo("Casa Ferreira")
                .jsonPath("$.address")
                .isEqualTo(address.value)
                .jsonPath("$.languages")
                .isEqualTo(listOf("en", "pt"))
                .jsonPath("$.permissions[?(@ == 'account:accounts:view')]")
                .exists()
                .jsonPath("$.version")
                .isEqualTo(account.version)
        }

        @Test
        fun `answers 403 to a person outside the account`() {
            // given
            val account = accounts.anAccount()
            val stranger = people.anOwner(accounts.anAccount().id)

            // when
            val response =
                client
                    .get()
                    .uri("/accounts/{id}", account.id.value)
                    .headers(signedIn.signedIn(stranger))
                    .exchange()

            // then
            response
                .expectStatus()
                .isForbidden
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("access.denied")
        }

        @Test
        fun `answers 403 for an account that doesn't exist`() {
            // given
            val owner = people.anOwner(accounts.anAccount().id)

            // when
            val response =
                client
                    .get()
                    .uri("/accounts/{id}", UUID.randomUUID())
                    .headers(signedIn.signedIn(owner))
                    .exchange()

            // then
            response
                .expectStatus()
                .isForbidden
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("access.denied")
        }
    }
}
