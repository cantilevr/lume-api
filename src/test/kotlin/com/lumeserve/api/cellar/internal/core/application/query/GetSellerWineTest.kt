package com.lumeserve.api.cellar.internal.core.application.query

import com.lumeserve.api.account.internal.core.domain.PublicAddress
import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.account.testing.AccountRows
import com.lumeserve.api.cellar.internal.core.application.view.InLanguage
import com.lumeserve.api.cellar.internal.core.application.view.PublicOfferView
import com.lumeserve.api.cellar.internal.core.application.view.PublicWineView
import com.lumeserve.api.cellar.internal.core.domain.Alcohol
import com.lumeserve.api.cellar.internal.core.domain.Producer
import com.lumeserve.api.cellar.internal.core.domain.Region
import com.lumeserve.api.cellar.internal.core.domain.Vintage
import com.lumeserve.api.cellar.internal.core.domain.WineFacts
import com.lumeserve.api.cellar.internal.core.domain.WineStatus
import com.lumeserve.api.cellar.testing.CellarFixtures
import com.lumeserve.api.cellar.testing.WineBuilder
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.files.FileKeys
import com.lumeserve.api.platform.files.FileType
import com.lumeserve.api.platform.security.Actor
import com.lumeserve.api.platform.security.AnonymousActor
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.FakeFileStore
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.platform.testing.fixtures.attempt
import com.lumeserve.api.platform.testing.fixtures.refusalCode
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Language.EN
import com.lumeserve.api.shared.Language.PT
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.ListingId
import com.lumeserve.api.shared.Module
import com.lumeserve.api.shared.Money
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import java.time.Year
import java.util.UUID

@Import(AccountFixtures::class, IdentityFixtures::class, CellarFixtures::class)
class GetSellerWineTest(
    dispatcher: Dispatcher,
    clock: TestClock,
    private val accounts: AccountBuilder,
    private val accountRows: AccountRows,
    private val people: PersonBuilder,
    private val wines: WineBuilder,
    private val files: FakeFileStore,
) : UseCaseTest(dispatcher, clock) {
    @Nested
    inner class Anyone {
        @Test
        fun `reads a published wine whole, in one language`() {
            // given
            val (account, address) = aSeller()
            val sheet = FileKeys.final(account, Module.CELLAR, FileType.PDF)
            val photo = FileKeys.final(account, Module.LISTING, FileType.PNG)
            val wine =
                wines.aWine(
                    account,
                    WineFacts(
                        Producer.of("Quinta do Crasto"),
                        Region.of("Douro"),
                        wines.grapes("Touriga Nacional", "Tinta Roriz"),
                        Vintage.of(2019, Year.of(2026)),
                        Alcohol.of(140),
                    ),
                    name = wines.aText(PT to "Reserva"),
                    notes = wines.aText(PT to "Fruta preta"),
                    offers =
                        listOf(
                            wines
                                .anOffer(volumeMl = 750, units = 6, cents = 9000)
                                .copy(label = wines.aText(PT to "Caixa")),
                        ),
                    status = WineStatus.PUBLISHED,
                    photo = photo,
                    sheet = sheet,
                )

            // when
            val found = get(address, wine.listing.id)

            // then
            found shouldBe
                InLanguage(
                    PT,
                    PublicWineView(
                        id = wine.wine.listing,
                        producer = "Quinta do Crasto",
                        name = "Reserva",
                        region = "Douro",
                        grapes = listOf("Touriga Nacional", "Tinta Roriz"),
                        vintage = 2019,
                        alcohol = 140,
                        notes = "Fruta preta",
                        offers =
                            listOf(
                                PublicOfferView(
                                    wine.listing.offers
                                        .single()
                                        .id,
                                    "Caixa",
                                    750,
                                    6,
                                    Money.euros(9000),
                                ),
                            ),
                        photoUrl = files.publicUrl(photo).toString(),
                        sheetUrl = files.publicUrl(sheet).toString(),
                    ),
                )
        }

        @Test
        fun `includes a signed-in person`() {
            // given
            val (account, address) = aSeller()
            val wine = wines.aPublishedWine(account)

            // when
            val found = get(address, wine.listing.id, by = people.aPerson().actor)

            // then
            found.value.name shouldBe "Vinhas Velhas"
        }
    }

    @Nested
    inner class `The language` {
        @Test
        fun `is the first of the seller's languages the buyer accepts`() {
            // given
            val (account, address) = aSeller(Languages.of(listOf(PT, EN)))
            val wine =
                wines.aPublishedWine(
                    account,
                    name = wines.aText(PT to "Vinhas Velhas", EN to "Old Vines"),
                    notes = wines.aText(PT to "Fruta preta", EN to "Black fruit"),
                    offers =
                        listOf(
                            wines.anOffer().copy(label = wines.aText(PT to "Caixa", EN to "Case")),
                        ),
                )

            // when
            val english = get(address, wine.listing.id, accepted = listOf(EN, PT))
            val portuguese = get(address, wine.listing.id, accepted = listOf(PT, EN))

            // then
            english.language shouldBe EN
            with(english.value) {
                name shouldBe "Old Vines"
                notes shouldBe "Black fruit"
                offers.single().label shouldBe "Case"
            }
            portuguese.language shouldBe PT
            portuguese.value.name shouldBe "Vinhas Velhas"
        }

        @Test
        fun `is the seller's main one when the buyer accepts none`() {
            // given
            val (account, address) = aSeller(Languages.of(listOf(EN, PT)))
            val wine =
                wines.aPublishedWine(
                    account,
                    name =
                        wines.aText(
                            PT to "Vinhas Velhas",
                            EN to "Old Vines",
                        ),
                )

            // when
            val found = get(address, wine.listing.id)

            // then
            found.language shouldBe EN
            found.value.name shouldBe "Old Vines"
        }

        @Test
        fun `is the seller's one language, whatever the buyer asks`() {
            // given
            val (account, address) = aSeller()
            val wine = wines.aPublishedWine(account)

            // when
            val found = get(address, wine.listing.id, accepted = listOf(EN))

            // then
            found.language shouldBe PT
            found.value.name shouldBe "Vinhas Velhas"
        }

        @Test
        fun `falls back to the seller's other language for a text missing in it`() {
            // given
            val (account, address) = aSeller(Languages.of(listOf(PT, EN)))
            val wine =
                wines.aPublishedWine(
                    account,
                    name = wines.aText(PT to "Vinhas Velhas"),
                    notes = wines.aText(PT to "Fruta preta"),
                    offers = listOf(wines.anOffer().copy(label = wines.aText(PT to "Caixa"))),
                )

            // when
            val found = get(address, wine.listing.id, accepted = listOf(EN))

            // then
            found.language shouldBe EN
            with(found.value) {
                name shouldBe "Vinhas Velhas"
                notes shouldBe "Fruta preta"
                offers.single().label shouldBe "Caixa"
            }
        }

        @Test
        fun `never shows a text in a language the seller removed`() {
            // given
            val (account, address) = aSeller(Languages.of(listOf(PT, EN)))
            val wine =
                wines.aPublishedWine(
                    account,
                    name = wines.aText(PT to "Vinhas Velhas", EN to "Old Vines"),
                    notes = wines.aText(EN to "Black fruit"),
                    offers = listOf(wines.anOffer().copy(label = wines.aText(EN to "Case"))),
                )
            accountRows.rewriteLanguagesIn(account, listOf("pt" to 1))

            // when
            val found = get(address, wine.listing.id, accepted = listOf(EN))

            // then
            found.language shouldBe PT
            with(found.value) {
                name shouldBe "Vinhas Velhas"
                notes.shouldBeNull()
                offers.single().label.shouldBeNull()
            }
        }
    }

    @Nested
    inner class `Refuses as wine not found` {
        @Test
        fun `a draft`() {
            // given
            val (account, address) = aSeller()
            val draft =
                wines.aWine(
                    account,
                    name = wines.aText(PT to "Rascunho"),
                    offers = listOf(wines.anOffer()),
                )

            // when
            val result = attempt { get(address, draft.listing.id) }

            // then
            refusalCode(result) shouldBe "cellar.wine.not_found"
        }

        @Test
        fun `another seller's wine`() {
            // given
            val (_, address) = aSeller()
            val (other, _) = aSeller()
            val theirs = wines.aPublishedWine(other)

            // when
            val result = attempt { get(address, theirs.listing.id) }

            // then
            refusalCode(result) shouldBe "cellar.wine.not_found"
        }

        @Test
        fun `an id with no wine`() {
            // given
            val (_, address) = aSeller()

            // when
            val result = attempt { get(address, ListingId(UUID.randomUUID())) }

            // then
            refusalCode(result) shouldBe "cellar.wine.not_found"
        }
    }

    @Nested
    inner class `Refuses as seller not found` {
        @Test
        fun `an address no account has`() {
            // when
            val result = attempt { get(anAddress(), ListingId(UUID.randomUUID())) }

            // then
            refusalCode(result) shouldBe "cellar.seller.not_found"
        }

        @Test
        fun `an account with Cellar off`() {
            // given
            val address = anAddress()
            val account = accounts.anAccount(address = PublicAddress.of(address)).id
            val wine = wines.aPublishedWine(account)

            // when
            val result = attempt { get(address, wine.listing.id) }

            // then
            refusalCode(result) shouldBe "cellar.seller.not_found"
        }
    }

    private fun aSeller(languages: Languages = Languages.DEFAULT): Pair<AccountId, String> {
        val address = anAddress()
        val account =
            accounts
                .anAccount(
                    products = setOf(Module.CELLAR),
                    address = PublicAddress.of(address),
                    languages = languages,
                ).id
        return account to address
    }

    private fun anAddress(): String = "casa-${UUID.randomUUID().toString().take(8)}"

    private fun get(
        address: String,
        wine: ListingId,
        accepted: List<Language> = emptyList(),
        by: Actor = AnonymousActor,
    ): InLanguage<PublicWineView> = ask(GetSellerWine.Query(address, wine, accepted), by = by)
}
