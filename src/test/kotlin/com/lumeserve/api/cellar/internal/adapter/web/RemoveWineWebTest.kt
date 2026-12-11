package com.lumeserve.api.cellar.internal.adapter.web

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.cellar.testing.CellarFixtures
import com.lumeserve.api.cellar.testing.WineBuilder
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.SessionBuilder
import com.lumeserve.api.identity.testing.TestPerson
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.ListingId
import com.lumeserve.api.shared.Module
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.client.RestTestClient
import java.time.Clock
import java.util.UUID

@Import(AccountFixtures::class, IdentityFixtures::class, CellarFixtures::class)
class RemoveWineWebTest(
    client: RestTestClient,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val signedIn: SessionBuilder,
    private val wines: WineBuilder,
) : WebTest(client) {
    @Nested
    inner class `An owner` {
        @Test
        fun `removes a wine, answering 204, then it's gone from the list and answers 404`() {
            // given
            val (account, owner) = aSeller()
            val record = wines.aWine(account)

            // when
            val response = remove(owner, account, record.listing.id, "?version=0")

            // then
            response
                .expectStatus()
                .isNoContent
                .expectBody()
                .isEmpty
            client
                .get()
                .uri("/accounts/{accountId}/cellar/wines", account.value)
                .headers(signedIn.signedIn(owner))
                .exchange()
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.items")
                .isEmpty
            client
                .get()
                .uri(
                    "/accounts/{accountId}/cellar/wines/{wineId}",
                    account.value,
                    record.listing.id.value,
                ).headers(signedIn.signedIn(owner))
                .exchange()
                .expectStatus()
                .isNotFound
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("cellar.wine.not_found")
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `no version, as a malformed field`() {
            // given
            val (account, owner) = aSeller()
            val record = wines.aWine(account)

            // when
            val response = remove(owner, account, record.listing.id, "")

            // then
            response
                .expectStatus()
                .isEqualTo(400)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("request.malformed")
                .jsonPath("$.errors[0].field")
                .isEqualTo("version")
                .jsonPath("$.errors[0].code")
                .isEqualTo("request.field.malformed")
        }

        @Test
        fun `a version that isn't the wine's, as 409 stale`() {
            // given
            val (account, owner) = aSeller()
            val record = wines.aWine(account)

            // when
            val response = remove(owner, account, record.listing.id, "?version=3")

            // then
            response
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("conflict.stale")
        }

        @Test
        fun `a wine the account doesn't have, as 404`() {
            // given
            val (account, owner) = aSeller()

            // when
            val response = remove(owner, account, ListingId(UUID.randomUUID()), "?version=0")

            // then
            response
                .expectStatus()
                .isNotFound
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("cellar.wine.not_found")
        }
    }

    private fun aSeller(): Pair<AccountId, TestPerson> {
        val account = accounts.anAccount(products = setOf(Module.CELLAR)).id
        return account to people.anOwner(account)
    }

    private fun remove(
        person: TestPerson,
        account: AccountId,
        wine: ListingId,
        query: String,
    ): RestTestClient.ResponseSpec =
        client
            .delete()
            .uri("/accounts/${account.value}/cellar/wines/${wine.value}$query")
            .headers(signedIn.signedIn(person))
            .headers {
                it.set("Idempotency-Key", CommandId.new(Clock.systemUTC()).value.toString())
            }.exchange()
}
