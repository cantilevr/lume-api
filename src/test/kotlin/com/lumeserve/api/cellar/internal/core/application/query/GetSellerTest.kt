package com.lumeserve.api.cellar.internal.core.application.query

import com.lumeserve.api.account.internal.core.domain.AccountName
import com.lumeserve.api.account.internal.core.domain.PhoneNumber
import com.lumeserve.api.account.internal.core.domain.PublicAddress
import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.cellar.internal.core.application.port.WineFilters
import com.lumeserve.api.cellar.internal.core.application.view.SellerView
import com.lumeserve.api.cellar.internal.core.domain.Alcohol
import com.lumeserve.api.cellar.internal.core.domain.Producer
import com.lumeserve.api.cellar.internal.core.domain.Region
import com.lumeserve.api.cellar.internal.core.domain.WineFacts
import com.lumeserve.api.cellar.testing.CellarFixtures
import com.lumeserve.api.cellar.testing.WineBuilder
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.platform.security.Actor
import com.lumeserve.api.platform.security.AnonymousActor
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.platform.testing.fixtures.attempt
import com.lumeserve.api.platform.testing.fixtures.refusalCode
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language.EN
import com.lumeserve.api.shared.Language.PT
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.Module
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.context.annotation.Import
import java.time.Duration
import java.util.UUID

@Import(AccountFixtures::class, IdentityFixtures::class, CellarFixtures::class)
class GetSellerTest(
    dispatcher: Dispatcher,
    private val clock: TestClock,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val wines: WineBuilder,
) : UseCaseTest(dispatcher, clock) {
    @Nested
    inner class Anyone {
        @Test
        fun `reads the seller's details and their published wines' filters`() {
            // given
            val address = anAddress()
            val account =
                accounts
                    .anAccount(
                        name = AccountName.of("Garrafeira Nacional"),
                        products = setOf(Module.CELLAR),
                        logo = FileKey("accounts/a/account/logo.png"),
                        whatsapp = PhoneNumber.of("+351912345678"),
                        address = PublicAddress.of(address),
                        languages = Languages.of(listOf(EN, PT)),
                    ).id
            wines.aPublishedWine(account, facts("Luis Pato", "Bairrada", "Baga"))
            wines.aPublishedWine(
                account,
                facts("Quinta do Crasto", "Douro", "Touriga Nacional", "Tinta Roriz"),
            )
            wines.aWine(account, facts("A Draft Producer", "Alentejo", "Aragonez"))

            // when
            val view = get(address)

            // then
            view shouldBe
                SellerView(
                    "Garrafeira Nacional",
                    "https://files.test/accounts/a/account/logo.png",
                    "+351912345678",
                    Languages.of(listOf(EN, PT)),
                    WineFilters(
                        producers = listOf("Luis Pato", "Quinta do Crasto"),
                        regions = listOf("Bairrada", "Douro"),
                        grapes = listOf("Baga", "Tinta Roriz", "Touriga Nacional"),
                    ),
                )
        }

        @Test
        fun `leaves a published wine without a region out of the regions`() {
            // given
            val (account, address) = aSeller()
            wines.aPublishedWine(
                account,
                WineFacts(
                    Producer.of("Luis Pato"),
                    null,
                    wines.grapes("Baga"),
                    alcohol = Alcohol.of(135),
                ),
            )

            // when
            val filters = get(address).filters

            // then
            filters shouldBe WineFilters(listOf("Luis Pato"), emptyList(), listOf("Baga"))
        }

        @Test
        fun `reads a seller without published wines, logo or WhatsApp`() {
            // given
            val (account, address) = aSeller()
            wines.aWine(account, facts("Luis Pato", "Bairrada", "Baga"))

            // when
            val view = get(address)

            // then
            view.logoUrl shouldBe null
            view.whatsapp shouldBe null
            view.languages shouldBe Languages.DEFAULT
            view.filters shouldBe WineFilters(emptyList(), emptyList(), emptyList())
        }

        @Test
        fun `finds the seller by the address in another case`() {
            // given
            val (account, address) = aSeller()
            wines.aPublishedWine(account)

            // when
            val view = get(address.uppercase())

            // then
            view.filters.producers shouldBe listOf("Luis Pato")
        }

        @Test
        fun `reads another seller's wines only`() {
            // given
            val (account, address) = aSeller()
            wines.aPublishedWine(account, facts("Luis Pato", "Bairrada", "Baga"))
            val (other, _) = aSeller()
            wines.aPublishedWine(other, facts("Quinta do Crasto", "Douro", "Touriga Nacional"))

            // when
            val filters = get(address).filters

            // then
            filters.producers shouldBe listOf("Luis Pato")
        }

        @Test
        fun `includes a signed-in person`() {
            // given
            val (_, address) = aSeller()
            val person = people.aPerson()

            // when
            val view = get(address, by = person.actor)

            // then
            view.filters shouldBe WineFilters(emptyList(), emptyList(), emptyList())
        }
    }

    @Nested
    @Isolated
    inner class `Moving the clock` {
        @Test
        fun `reads each filter once, case and accents ignored, spelled as its newest wine`() {
            // given
            val (account, address) = aSeller()
            wines.aPublishedWine(account, facts("quinta do crasto", "Évora", "touriga nacional"))
            clock.advance(Duration.ofMinutes(1))
            wines.aPublishedWine(account, facts("Quinta do Crasto", "Douro", "Touriga Nacional"))
            clock.advance(Duration.ofMinutes(1))
            wines.aPublishedWine(account, facts("Adega Mãe", "evora", "Alvarinho"))

            // when
            val filters = get(address).filters

            // then
            filters shouldBe
                WineFilters(
                    producers = listOf("Adega Mãe", "Quinta do Crasto"),
                    regions = listOf("Douro", "evora"),
                    grapes = listOf("Alvarinho", "Touriga Nacional"),
                )
        }
    }

    @Nested
    inner class `Refuses as seller not found` {
        @Test
        fun `an address no account has`() {
            // when
            val result = attempt { get(anAddress()) }

            // then
            refusalCode(result) shouldBe "cellar.seller.not_found"
        }

        @Test
        fun `an address that isn't valid`() {
            // when
            val result = attempt { get("not an address!") }

            // then
            refusalCode(result) shouldBe "cellar.seller.not_found"
        }

        @Test
        fun `an account with Cellar off`() {
            // given
            val address = anAddress()
            accounts.anAccount(address = PublicAddress.of(address))

            // when
            val result = attempt { get(address) }

            // then
            refusalCode(result) shouldBe "cellar.seller.not_found"
        }
    }

    private fun aSeller(): Pair<AccountId, String> {
        val address = anAddress()
        val account =
            accounts
                .anAccount(
                    products = setOf(Module.CELLAR),
                    address = PublicAddress.of(address),
                ).id
        return account to address
    }

    private fun anAddress(): String = "casa-${UUID.randomUUID().toString().take(8)}"

    private fun facts(
        producer: String,
        region: String,
        vararg grapes: String,
    ): WineFacts =
        WineFacts(
            Producer.of(producer),
            Region.of(region),
            wines.grapes(*grapes),
            alcohol = Alcohol.of(135),
        )

    private fun get(
        address: String,
        by: Actor = AnonymousActor,
    ): SellerView = ask(GetSeller.Query(address), by = by)
}
