package com.lumeserve.api.cellar.internal.adapter.web

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.cellar.internal.core.domain.Producer
import com.lumeserve.api.cellar.internal.core.domain.WineFacts
import com.lumeserve.api.cellar.testing.CellarFixtures
import com.lumeserve.api.cellar.testing.WineBuilder
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.SessionBuilder
import com.lumeserve.api.identity.testing.TestPerson
import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language.PT
import com.lumeserve.api.shared.Module
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.client.RestTestClient
import java.util.UUID

@Import(AccountFixtures::class, IdentityFixtures::class, CellarFixtures::class)
class GetWineWebTest(
    client: RestTestClient,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val signedIn: SessionBuilder,
    private val wines: WineBuilder,
) : WebTest(client) {
    @Nested
    inner class `An owner` {
        @Test
        fun `answers 200 with the wine`() {
            // given
            val (account, owner) = aSeller()
            val record =
                wines.aWine(
                    account,
                    WineFacts(producer = Producer.of("Luis Pato")),
                    name = wines.aText(PT to "Vinhas Velhas"),
                    offers = listOf(wines.anOffer()),
                )

            // when
            val response = get(owner, account, record.listing.id.value)

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.id")
                .isEqualTo(
                    record.listing.id.value
                        .toString(),
                ).jsonPath("$.producer")
                .isEqualTo("Luis Pato")
                .jsonPath("$.name.pt")
                .isEqualTo("Vinhas Velhas")
                .jsonPath("$.offers[0].id")
                .isEqualTo(
                    record.listing.offers
                        .single()
                        .id.value
                        .toString(),
                ).jsonPath("$.offers[0].price.cents")
                .isEqualTo(1250)
                .jsonPath("$.sheetUrl")
                .isEqualTo(null)
                .jsonPath("$.status")
                .isEqualTo("DRAFT")
                .jsonPath("$.version")
                .isEqualTo(0)
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `a wine not in the account is 404 not found`() {
            // given
            val (account, owner) = aSeller()

            // when
            val response = get(owner, account, UUID.randomUUID())

            // then
            response
                .expectStatus()
                .isNotFound
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("cellar.wine.not_found")
        }

        @Test
        fun `a wine id that isn't one is malformed on wineId`() {
            // given
            val (account, owner) = aSeller()

            // when
            val response =
                client
                    .get()
                    .uri("/accounts/{accountId}/cellar/wines/{wineId}", account.value, "nope")
                    .headers(signedIn.signedIn(owner))
                    .exchange()

            // then
            response
                .expectStatus()
                .isBadRequest
                .expectBody()
                .jsonPath("$.errors[0].field")
                .isEqualTo("wineId")
        }
    }

    private fun aSeller(): Pair<AccountId, TestPerson> {
        val account = accounts.anAccount(products = setOf(Module.CELLAR)).id
        return account to people.anOwner(account)
    }

    private fun get(
        person: TestPerson,
        account: AccountId,
        wine: UUID,
    ): RestTestClient.ResponseSpec =
        client
            .get()
            .uri("/accounts/{accountId}/cellar/wines/{wineId}", account.value, wine)
            .headers(signedIn.signedIn(person))
            .exchange()
}
