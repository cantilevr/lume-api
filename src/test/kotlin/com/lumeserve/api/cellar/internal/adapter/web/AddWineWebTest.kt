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
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.testing.WebTest
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language.PT
import com.lumeserve.api.shared.ListingId
import com.lumeserve.api.shared.Module
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import java.time.Clock
import java.time.Year
import java.util.UUID

@Import(AccountFixtures::class, IdentityFixtures::class, CellarFixtures::class)
class AddWineWebTest(
    client: RestTestClient,
    private val clock: Clock,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val signedIn: SessionBuilder,
    private val wines: WineBuilder,
) : WebTest(client) {
    @Nested
    inner class `An owner` {
        @Test
        fun `adds a wine, answering 201 with its facts, as a draft`() {
            // given
            val (account, owner) = aSeller()

            // when
            val response = add(owner, account, aWholeWine())

            // then
            var id = ""
            response
                .expectStatus()
                .isCreated
                .expectBody()
                .jsonPath("$.producer")
                .isEqualTo("Luis Pato")
                .jsonPath("$.region")
                .isEqualTo("Bairrada")
                .jsonPath("$.grapes")
                .isEqualTo(listOf("Baga", "Touriga Nacional"))
                .jsonPath("$.vintage")
                .isEqualTo(2019)
                .jsonPath("$.alcohol")
                .isEqualTo(135)
                .jsonPath("$.photoUrl")
                .isEqualTo(null)
                .jsonPath("$.sheetUrl")
                .isEqualTo(null)
                .jsonPath("$.status")
                .isEqualTo("DRAFT")
                .jsonPath("$.missing")
                .isEmpty
                .jsonPath("$.version")
                .isEqualTo(0)
                .jsonPath("$.id")
                .value(String::class.java) { id = it }
            val wine = wines.load(account, ListingId(UUID.fromString(id)))
            wine
                .shouldNotBeNull()
                .facts.producer
                ?.value shouldBe "Luis Pato"
        }

        @Test
        fun `answers its name, tasting notes and offers, a blank text left out`() {
            // given
            val (account, owner) = aSeller()

            // when
            val response = add(owner, account, aWholeWine())

            // then
            response
                .expectStatus()
                .isCreated
                .expectBody()
                .jsonPath("$.name.pt")
                .isEqualTo("Vinhas Velhas")
                .jsonPath("$.notes.pt")
                .isEqualTo("Fruta preta")
                .jsonPath("$.notes.en")
                .doesNotExist()
                .jsonPath("$.offers[0].id")
                .isNotEmpty
                .jsonPath("$.offers[1].label.pt")
                .isEqualTo("Caixa")
                .jsonPath("$.offers[1].volumeMl")
                .isEqualTo(750)
                .jsonPath("$.offers[1].units")
                .isEqualTo(6)
                .jsonPath("$.offers[1].price.cents")
                .isEqualTo(6900)
                .jsonPath("$.offers[1].price.currency")
                .isEqualTo("EUR")
        }

        @Test
        fun `adds an empty draft, with what it's missing`() {
            // given
            val (account, owner) = aSeller()

            // when
            val response = add(owner, account, """{"grapes": [], "offers": []}""")

            // then
            response
                .expectStatus()
                .isCreated
                .expectBody()
                .jsonPath("$.producer")
                .isEqualTo(null)
                .jsonPath("$.name")
                .isEqualTo(null)
                .jsonPath("$.missing")
                .isEqualTo(listOf("producer", "alcohol", "name", "offers"))
        }
    }

    @Nested
    inner class `Refused on its field` {
        @Test
        fun `a producer over 120 characters`() {
            refusedOn(
                "producer",
                "cellar.producer.too_long",
                """"producer": "${"a".repeat(121)}"""",
            )
        }

        @Test
        fun `a region over 120 characters`() {
            refusedOn("region", "cellar.region.too_long", """"region": "${"a".repeat(121)}"""")
        }

        @Test
        fun `a blank grape`() {
            refusedOn("grapes[1]", "cellar.grape.required", """"grapes": ["Baga", "  "]""")
        }

        @Test
        fun `the same grape twice, case and accents ignored`() {
            refusedOn("grapes", "cellar.grapes.duplicate", """"grapes": ["Baga", "BAGÁ"]""")
        }

        @Test
        fun `an 11th grape`() {
            val grapes = (1..11).joinToString { "\"Grape $it\"" }
            refusedOn("grapes", "cellar.grapes.too_many", """"grapes": [$grapes]""")
        }

        @Test
        fun `a 21st offer`() {
            val offers = (1..21).joinToString { offer(volumeMl = 100 + it) }
            refusedOn("offers", "listing.offers.too_many", """"offers": [$offers]""")
        }

        @Test
        fun `a vintage after this year`() {
            val next = Year.now(clock).value + 1
            refusedOn("vintage", "cellar.vintage.invalid", """"vintage": $next""")
        }

        @Test
        fun `alcohol over 25 percent`() {
            refusedOn("alcohol", "cellar.alcohol.invalid", """"alcohol": 251""")
        }

        @Test
        fun `a name over 120 characters`() {
            refusedOn(
                "name.pt",
                "listing.name.too_long",
                """"name": {"pt": "${"a".repeat(121)}"}""",
            )
        }

        @Test
        fun `tasting notes over 2000 characters, on notes`() {
            refusedOn(
                "notes.pt",
                "listing.description.too_long",
                """"notes": {"pt": "${"a".repeat(2001)}"}""",
            )
        }

        @Test
        fun `a name in a language that isn't pt or en`() {
            refusedOn("name.fr", "language.invalid", """"name": {"fr": "Vieilles vignes"}""")
        }

        @Test
        fun `a text too long beside a key that isn't a language, both at once`() {
            // given
            val (account, owner) = aSeller()

            // when
            val response =
                add(
                    owner,
                    account,
                    """{"name": {"fr": "Vin", "pt": "${"a".repeat(
                        121,
                    )}"}, "grapes": [], "offers": []}""",
                )

            // then
            response
                .expectStatus()
                .isEqualTo(422)
                .expectBody()
                .jsonPath("$.errors[*].field")
                .isEqualTo(listOf("name.fr", "name.pt"))
                .jsonPath("$.errors[*].code")
                .isEqualTo(listOf("language.invalid", "listing.name.too_long"))
        }

        @Test
        fun `a label over 80 characters`() {
            refusedOn(
                "offers[0].label.pt",
                "listing.label.too_long",
                """"offers": [${offer(label = """{"pt": "${"a".repeat(81)}"}""")}]""",
            )
        }

        @Test
        fun `a volume of 0`() {
            refusedOn(
                "offers[0].volumeMl",
                "listing.quantity.invalid",
                """"offers": [${offer(volumeMl = 0)}]""",
            )
        }

        @Test
        fun `a third offer with no price`() {
            refusedOn(
                "offers[2].price",
                "listing.offer.price_invalid",
                """"offers": [${offer()}, ${offer(units = 6)}, ${offer(cents = 0)}]""",
            )
        }

        @Test
        fun `a price without its cents, as a malformed field`() {
            malformedOn(
                "offers[0].price.cents",
                """"offers": [{"volumeMl": 750, "units": 1, "price": {"currency": "EUR"}}]""",
            )
        }

        @Test
        fun `a price in another currency, as a malformed field`() {
            malformedOn(
                "offers[0].price.currency",
                """"offers": [${offer().replace("EUR", "USD")}]""",
            )
        }

        @Test
        fun `a version, as an unknown field`() {
            refusedOn("version", "request.field.unknown", """"version": 0""")
        }

        @Test
        fun `an offer's id, as an unknown field`() {
            refusedOn(
                "offers[0].id",
                "request.field.unknown",
                """"offers": [${offer().replaceFirst(
                    "{",
                    """{"id": "${UUID.randomUUID()}", """,
                )}]""",
            )
        }

        @Test
        fun `every refusal of the form at once`() {
            // given
            val (account, owner) = aSeller()

            // when
            val response =
                add(
                    owner,
                    account,
                    """{"producer": "${"a".repeat(
                        121,
                    )}", "alcohol": 251, "grapes": [" "], "offers": []}""",
                )

            // then
            response
                .expectStatus()
                .isEqualTo(422)
                .expectBody()
                .jsonPath("$.errors[*].field")
                .isEqualTo(listOf("producer", "grapes[0]", "alcohol"))
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `a wine the account has, as 422 with its id`() {
            // given
            val (account, owner) = aSeller()
            val existing =
                wines.aWine(
                    account,
                    WineFacts(producer = Producer.of("Luis Pato")),
                    wines.aText(PT to "Vinhas Velhas"),
                )

            // when
            val response =
                add(
                    owner,
                    account,
                    """{"producer": "Luis Pato", "name": {"pt": "Vinhas Velhas"}, "grapes": [], "offers": []}""",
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
                    existing.listing.id.value
                        .toString(),
                )
        }

        @Test
        fun `with Cellar off, as product off`() {
            // given
            val account = accounts.anAccount().id
            val owner = people.anOwner(account)

            // when
            val response = add(owner, account, """{"grapes": [], "offers": []}""")

            // then
            response
                .expectStatus()
                .isForbidden
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("product.off")
        }

        @Test
        fun `without cellar wines add, as access denied`() {
            // given
            val (account, _) = aSeller()
            val stranger = people.aPerson()

            // when
            val response = add(stranger, account, """{"grapes": [], "offers": []}""")

            // then
            response
                .expectStatus()
                .isForbidden
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("access.denied")
        }
    }

    private fun aSeller(): Pair<AccountId, TestPerson> {
        val account = accounts.anAccount(products = setOf(Module.CELLAR)).id
        return account to people.anOwner(account)
    }

    private fun aWholeWine(): String =
        """
        {
          "producer": " Luis Pato ",
          "region": "Bairrada",
          "grapes": ["Baga", " Touriga Nacional "],
          "vintage": 2019,
          "alcohol": 135,
          "name": {"pt": "Vinhas Velhas"},
          "notes": {"pt": "Fruta preta", "en": "   "},
          "offers": [${offer()}, ${offer(label = """{"pt": "Caixa"}""", units = 6, cents = 6900)}]
        }
        """

    private fun offer(
        label: String = "null",
        volumeMl: Int = 750,
        units: Int = 1,
        cents: Long = 1250,
    ): String =
        """{"label": $label, "volumeMl": $volumeMl, "units": $units, "price": {"cents": $cents, "currency": "EUR"}}"""

    private fun malformedOn(
        field: String,
        body: String,
    ) {
        // given
        val (account, owner) = aSeller()

        // when
        val response = add(owner, account, """{$body, "grapes": []}""")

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

    private fun refusedOn(
        field: String,
        code: String,
        body: String,
    ) {
        // given
        val (account, owner) = aSeller()
        val fields = listOf("grapes", "offers").filterNot { body.contains("\"$it\"") }
        val rest = fields.joinToString("") { """, "$it": []""" }

        // when
        val response = add(owner, account, "{$body$rest}")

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

    private fun add(
        person: TestPerson,
        account: AccountId,
        body: String,
    ): RestTestClient.ResponseSpec =
        client
            .post()
            .uri("/accounts/{accountId}/cellar/wines", account.value)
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
