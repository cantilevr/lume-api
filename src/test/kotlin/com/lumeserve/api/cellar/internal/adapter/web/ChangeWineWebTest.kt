package com.lumeserve.api.cellar.internal.adapter.web

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.cellar.internal.core.application.service.WineRecord
import com.lumeserve.api.cellar.internal.core.domain.Producer
import com.lumeserve.api.cellar.internal.core.domain.WineFacts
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
class ChangeWineWebTest(
    client: RestTestClient,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val signedIn: SessionBuilder,
    private val wines: WineBuilder,
) : WebTest(client) {
    @Nested
    inner class `An owner` {
        @Test
        fun `changes a wine, answering 200 with it, an offer kept by id keeping its id`() {
            // given
            val (account, owner) = aSeller()
            val record = wines.aWine(account, offers = listOf(wines.anOffer()))
            val kept =
                record.listing.offers
                    .single()
                    .id.value

            // when
            val response =
                change(
                    owner,
                    account,
                    record,
                    """
                    {
                      "version": 0,
                      "producer": " Luis Pato ",
                      "region": "Bairrada",
                      "grapes": ["Baga"],
                      "vintage": 2019,
                      "alcohol": 135,
                      "name": {"pt": "Vinhas Velhas"},
                      "notes": {"pt": "Fruta preta"},
                      "offers": [${offer(id = kept, cents = 1500)}, ${offer(units = 6)}]
                    }
                    """,
                )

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
                .jsonPath("$.grapes")
                .isEqualTo(listOf("Baga"))
                .jsonPath("$.name.pt")
                .isEqualTo("Vinhas Velhas")
                .jsonPath("$.notes.pt")
                .isEqualTo("Fruta preta")
                .jsonPath("$.offers[0].id")
                .isEqualTo(kept.toString())
                .jsonPath("$.offers[0].price.cents")
                .isEqualTo(1500)
                .jsonPath("$.offers[1].units")
                .isEqualTo(6)
                .jsonPath("$.missing")
                .isEmpty
                .jsonPath("$.status")
                .isEqualTo("DRAFT")
                .jsonPath("$.version")
                .isEqualTo(1)
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `no version, as a malformed field`() {
            malformedOn("version", """{"grapes": [], "offers": []}""")
        }

        @Test
        fun `an offer id that isn't one, as a malformed field`() {
            malformedOn(
                "offers[0].id",
                """{"version": 0, "grapes": [], "offers": [${offer().replaceFirst(
                    "{",
                    """{"id": "not-an-id", """,
                )}]}""",
            )
        }

        @Test
        fun `an empty offer id, as a malformed field`() {
            malformedOn(
                "offers[0].id",
                """{"version": 0, "grapes": [], "offers": [${offer().replaceFirst(
                    "\"id\": null",
                    "\"id\": \"\"",
                )}]}""",
            )
        }

        @Test
        fun `a producer over 120 characters, on its field`() {
            // given
            val (account, owner) = aSeller()
            val record = wines.aWine(account)

            // when
            val response =
                change(
                    owner,
                    account,
                    record,
                    """{"version": 0, "producer": "${"a".repeat(
                        121,
                    )}", "grapes": [], "offers": []}""",
                )

            // then
            response
                .expectStatus()
                .isEqualTo(422)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("request.invalid")
                .jsonPath("$.errors[0].field")
                .isEqualTo("producer")
                .jsonPath("$.errors[0].code")
                .isEqualTo("cellar.producer.too_long")
        }

        @Test
        fun `an 11th grape, on its field`() {
            val grapes = (1..11).joinToString { "\"Grape $it\"" }
            refusedOn(
                "grapes",
                "cellar.grapes.too_many",
                """{"version": 0, "grapes": [$grapes], "offers": []}""",
            )
        }

        @Test
        fun `a 21st offer, on its field`() {
            val offers = (1..21).joinToString { offer(volumeMl = 100 + it) }
            refusedOn(
                "offers",
                "listing.offers.too_many",
                """{"version": 0, "grapes": [], "offers": [$offers]}""",
            )
        }

        @Test
        fun `an offer id the wine doesn't have, on its field`() {
            // given
            val (account, owner) = aSeller()
            val record = wines.aWine(account)

            // when
            val response =
                change(
                    owner,
                    account,
                    record,
                    """{"version": 0, "grapes": [], "offers": [${offer(
                        id = UUID.randomUUID(),
                    )}]}""",
                )

            // then
            response
                .expectStatus()
                .isEqualTo(422)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("request.invalid")
                .jsonPath("$.errors[0].field")
                .isEqualTo("offers[0].id")
                .jsonPath("$.errors[0].code")
                .isEqualTo("listing.offer.not_found")
        }

        @Test
        fun `a version that isn't the wine's, as 409 stale`() {
            // given
            val (account, owner) = aSeller()
            val record = wines.aWine(account)

            // when
            val response =
                change(owner, account, record, """{"version": 4, "grapes": [], "offers": []}""")

            // then
            response
                .expectStatus()
                .isEqualTo(409)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("conflict.stale")
        }

        @Test
        fun `a change leaving a published wine incomplete, as 422 with what's missing`() {
            // given
            val (account, owner) = aSeller()
            val record = wines.aPublishedWine(account)

            // when
            val response =
                change(
                    owner,
                    account,
                    record,
                    """{"version": 0, "producer": "Luis Pato", "alcohol": 135, "grapes": [], "offers": []}""",
                )

            // then
            response
                .expectStatus()
                .isEqualTo(422)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("cellar.wine.incomplete")
                .jsonPath("$.params.missing")
                .isEqualTo(listOf("name", "offers"))
            wines.load(account, record.listing.id)?.version shouldBe 0
        }

        @Test
        fun `a change making the wine another's twin, as 422 with its id`() {
            // given
            val (account, owner) = aSeller()
            val luisPato = WineFacts(producer = Producer.of("Luis Pato"))
            val other = wines.aWine(account, luisPato, wines.aText(PT to "Vinhas Velhas"))
            val record = wines.aWine(account, luisPato, wines.aText(PT to "Baga Natural"))

            // when
            val response =
                change(
                    owner,
                    account,
                    record,
                    """{"version": 0, "producer": "Luis Pato", "name": {"pt": "Vinhas Velhas"},
                    |"grapes": [], "offers": []}
                    """.trimMargin(),
                )

            // then
            response
                .expectStatus()
                .isEqualTo(422)
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("cellar.wine.duplicate")
                .jsonPath("$.params.wine")
                .isEqualTo(
                    other.listing.id.value
                        .toString(),
                )
        }

        @Test
        fun `a wine the account doesn't have, as 404`() {
            // given
            val (account, owner) = aSeller()

            // when
            val response =
                change(
                    owner,
                    account,
                    ListingId(UUID.randomUUID()),
                    """{"version": 0, "grapes": [], "offers": []}""",
                )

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

    private fun offer(
        id: UUID? = null,
        volumeMl: Int = 750,
        units: Int = 1,
        cents: Long = 1250,
    ): String =
        """{"id": ${id?.let {
            "\"$it\""
        }}, "volumeMl": $volumeMl, "units": $units, "price": {"cents": $cents, "currency": "EUR"}}"""

    private fun refusedOn(
        field: String,
        code: String,
        body: String,
    ) {
        // given
        val (account, owner) = aSeller()
        val record = wines.aWine(account)

        // when
        val response = change(owner, account, record, body)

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
    }

    private fun malformedOn(
        field: String,
        body: String,
    ) {
        // given
        val (account, owner) = aSeller()
        val record = wines.aWine(account)

        // when
        val response = change(owner, account, record, body)

        // then
        response
            .expectStatus()
            .isEqualTo(400)
            .expectBody()
            .jsonPath("$.code")
            .isEqualTo("request.malformed")
            .jsonPath("$.errors[0].field")
            .isEqualTo(field)
            .jsonPath("$.errors[0].code")
            .isEqualTo("request.field.malformed")
    }

    private fun change(
        person: TestPerson,
        account: AccountId,
        record: WineRecord,
        body: String,
    ): RestTestClient.ResponseSpec = change(person, account, record.listing.id, body)

    private fun change(
        person: TestPerson,
        account: AccountId,
        wine: ListingId,
        body: String,
    ): RestTestClient.ResponseSpec =
        client
            .put()
            .uri("/accounts/{accountId}/cellar/wines/{wineId}", account.value, wine.value)
            .headers(signedIn.signedIn(person))
            .headers {
                it.set("Idempotency-Key", CommandId.new(Clock.systemUTC()).value.toString())
            }.contentType(MediaType.APPLICATION_JSON)
            .body(body)
            .exchange()
}
