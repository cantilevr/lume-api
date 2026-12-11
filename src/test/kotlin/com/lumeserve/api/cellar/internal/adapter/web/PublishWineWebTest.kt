package com.lumeserve.api.cellar.internal.adapter.web

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.cellar.internal.core.domain.Alcohol
import com.lumeserve.api.cellar.internal.core.domain.Producer
import com.lumeserve.api.cellar.internal.core.domain.WineFacts
import com.lumeserve.api.cellar.internal.core.domain.WineStatus
import com.lumeserve.api.cellar.testing.CellarFixtures
import com.lumeserve.api.cellar.testing.WineBuilder
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.SessionBuilder
import com.lumeserve.api.identity.testing.TestPerson
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language.PT
import com.lumeserve.api.shared.ListingId
import com.lumeserve.api.shared.Module
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import java.time.Clock
import java.util.UUID

@Import(AccountFixtures::class, IdentityFixtures::class, CellarFixtures::class)
class PublishWineWebTest(
    client: RestTestClient,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val signedIn: SessionBuilder,
    private val wines: WineBuilder,
) : WebTest(client) {
    @Nested
    inner class `An owner` {
        @Test
        fun `publishes a complete draft, answering 200 with the wine published`() {
            // given
            val (account, owner) = aSeller()
            val record =
                wines.aWine(
                    account,
                    WineFacts(producer = Producer.of("Luis Pato"), alcohol = Alcohol.of(135)),
                    name = wines.aText(PT to "Vinhas Velhas"),
                    offers = listOf(wines.anOffer()),
                )

            // when
            val response = publish(owner, account, record.listing.id, """{"version": 0}""")

            // then
            response
                .expectStatus()
                .isOk
                .expectBody()
                .jsonPath("$.id")
                .isEqualTo("${record.listing.id.value}")
                .jsonPath("$.status")
                .isEqualTo("PUBLISHED")
                .jsonPath("$.missing")
                .isEmpty
                .jsonPath("$.version")
                .isEqualTo(1)
            wines.load(account, record.listing.id)?.status shouldBe WineStatus.PUBLISHED
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `an incomplete draft, as 422 with what's missing`() {
            // given
            val (account, owner) = aSeller()
            val record = wines.aWine(account, WineFacts(producer = Producer.of("Luis Pato")))

            // when
            val response = publish(owner, account, record.listing.id, """{"version": 0}""")

            // then
            response
                .expectStatus()
                .isEqualTo(422)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("cellar.wine.incomplete")
                .jsonPath("$.params.missing")
                .isEqualTo(listOf("alcohol", "name", "offers"))
            wines.load(account, record.listing.id)?.version shouldBe 0
        }

        @Test
        fun `no version, as a malformed field`() {
            // given
            val (account, owner) = aSeller()
            val record = wines.aPublishedWine(account)

            // when
            val response = publish(owner, account, record.listing.id, "{}")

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
            val record = wines.aPublishedWine(account)

            // when
            val response = publish(owner, account, record.listing.id, """{"version": 3}""")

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
            val response =
                publish(owner, account, ListingId(UUID.randomUUID()), """{"version": 0}""")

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

    private fun publish(
        person: TestPerson,
        account: AccountId,
        wine: ListingId,
        body: String,
    ): RestTestClient.ResponseSpec =
        client
            .put()
            .uri(
                "/accounts/{accountId}/cellar/wines/{wineId}/published",
                account.value,
                wine.value,
            ).headers(signedIn.signedIn(person))
            .headers {
                it.set("Idempotency-Key", CommandId.new(Clock.systemUTC()).value.toString())
            }.contentType(MediaType.APPLICATION_JSON)
            .body(body)
            .exchange()
}
