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
import com.lumeserve.api.platform.web.Cursor
import com.lumeserve.api.platform.web.Page
import com.lumeserve.api.platform.web.PageRequest
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Language.EN
import com.lumeserve.api.shared.Language.PT
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.ListingId
import com.lumeserve.api.shared.Module
import com.lumeserve.api.shared.Money
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import java.time.Year
import java.util.UUID

@Import(AccountFixtures::class, IdentityFixtures::class, CellarFixtures::class)
class ListSellerWinesTest(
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
        fun `reads each published wine whole, in one language`() {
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
            val listed = list(address)

            // then
            listed.language shouldBe PT
            listed.value.next.shouldBeNull()
            listed.value.total.shouldBeNull()
            listed.value.items shouldContainExactly
                listOf(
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
        fun `never reads a draft`() {
            // given
            val (account, address) = aSeller()
            wines.aPublishedWine(account, facts("Luis Pato"))
            wines.aWine(
                account,
                facts("A Draft Producer"),
                name = wines.aText(PT to "Rascunho"),
                offers = listOf(wines.anOffer()),
            )

            // when
            val items = list(address).value.items

            // then
            items.map { it.producer } shouldContainExactly listOf("Luis Pato")
        }

        @Test
        fun `reads in the list's order, a page at a time, none skipped or repeated`() {
            // given
            val (account, address) = aSeller()
            wines.aPublishedWine(account, facts("Quinta do Crasto", "Douro"))
            wines.aPublishedWine(account, facts("Alvaro Castro", "douro"))
            wines.aPublishedWine(account, facts("álvaro castro", "Dão"))
            wines.aPublishedWine(account, facts("ALVARO CASTRO", "Bairrada"))

            // when
            val paged = mutableListOf<PublicWineView>()
            var after: Cursor? = null
            var pages = 0
            do {
                val page = list(address, page = PageRequest(after, limit = 1, count = false)).value
                paged += page.items
                after = page.next
                pages++
            } while (after != null && pages <= 4)

            // then
            pages shouldBe 4
            paged.map { it.producer to it.region } shouldContainExactly
                listOf(
                    "ALVARO CASTRO" to "Bairrada",
                    "álvaro castro" to "Dão",
                    "Alvaro Castro" to "douro",
                    "Quinta do Crasto" to "Douro",
                )
        }

        @Test
        fun `filters by a whole producer, region or grape, case and accents ignored`() {
            // given
            val (account, address) = aSeller()
            wines.aPublishedWine(account, facts("Álvaro Castro", "Dão", "Touriga Nacional"))
            wines.aPublishedWine(account, facts("Alvaro Castro", "Bairrada", "Baga"))
            wines.aPublishedWine(account, facts("Quinta do Crasto", "Douro", "Touriga Nacional"))
            wines.aWine(account, facts("alvaro castro", "dao", "touriga nacional"))

            // when
            val byProducer = filtered(address, producer = "alvaro castro").value.items
            val byRegion = filtered(address, region = "DAO").value.items
            val byGrape = filtered(address, grape = "touriga nacional").value.items
            val byBoth = filtered(address, producer = "ALVARO CASTRO", grape = "Baga").value.items
            val byPrefix = filtered(address, producer = "Alvaro").value.items

            // then
            byProducer.map { it.region } shouldContainExactly listOf("Bairrada", "Dão")
            byRegion.map { it.producer } shouldContainExactly listOf("Álvaro Castro")
            byGrape.map { it.producer } shouldContainExactly
                listOf("Álvaro Castro", "Quinta do Crasto")
            byBoth.map { it.region } shouldContainExactly listOf("Bairrada")
            byPrefix.shouldBeEmpty()
        }

        @Test
        fun `reads by id only the seller's published wines, in the list's order`() {
            // given
            val (account, address) = aSeller()
            val (other, _) = aSeller()
            val crasto = wines.aPublishedWine(account, facts("Quinta do Crasto")).wine.listing
            val pato = wines.aPublishedWine(account, facts("Luis Pato")).wine.listing
            wines.aPublishedWine(account, facts("Alvaro Castro"))
            val draft = wines.aWine(account, facts("A Draft Producer")).wine.listing
            val elsewhere = wines.aPublishedWine(other, facts("Filipa Pato")).wine.listing
            val ids = setOf(crasto, pato, draft, elsewhere, ListingId(UUID.randomUUID()))

            // when
            val page = byIds(address, ids)

            // then
            page.items.map { it.id } shouldContainExactly listOf(pato, crasto)
            page.next.shouldBeNull()
        }

        @Test
        fun `reads by id every one asked, past the cursor and the limit`() {
            // given
            val (account, address) = aSeller()
            val ids =
                listOf("Alvaro Castro", "Luis Pato", "Quinta do Crasto")
                    .map { wines.aPublishedWine(account, facts(it)).wine.listing }
            val after = list(address, page = PageRequest(null, limit = 1, count = false)).value.next

            // when
            val page =
                byIds(address, ids.toSet(), page = PageRequest(after, limit = 1, count = false))

            // then
            page.items.map { it.id } shouldContainExactly ids
            page.next.shouldBeNull()
        }

        @Test
        fun `combines the ids with the other filters`() {
            // given
            val (account, address) = aSeller()
            val dao = wines.aPublishedWine(account, facts("Álvaro Castro", "Dão")).wine.listing
            val bairrada =
                wines.aPublishedWine(account, facts("Alvaro Castro", "Bairrada")).wine.listing

            // when
            val items = byIds(address, setOf(dao, bairrada), region = "dao").items

            // then
            items.map { it.id } shouldContainExactly listOf(dao)
        }

        @Test
        fun `reads none of another seller's wines`() {
            // given
            val (_, address) = aSeller()
            val (other, _) = aSeller()
            wines.aPublishedWine(other)

            // when
            val items = list(address).value.items

            // then
            items.shouldBeEmpty()
        }

        @Test
        fun `includes a signed-in person`() {
            // given
            val (account, address) = aSeller()
            wines.aPublishedWine(account)

            // when
            val items = list(address, by = people.aPerson().actor).value.items

            // then
            items.map { it.name } shouldContainExactly listOf("Vinhas Velhas")
        }
    }

    @Nested
    inner class `The language` {
        @Test
        fun `is the first of the seller's languages the buyer accepts`() {
            // given
            val (account, address) = aSeller(Languages.of(listOf(PT, EN)))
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
            val english = list(address, accepted = listOf(EN, PT))
            val portuguese = list(address, accepted = listOf(PT, EN))

            // then
            english.language shouldBe EN
            with(english.value.items.single()) {
                name shouldBe "Old Vines"
                notes shouldBe "Black fruit"
                offers.single().label shouldBe "Case"
            }
            portuguese.language shouldBe PT
            portuguese.value.items
                .single()
                .name shouldBe "Vinhas Velhas"
        }

        @Test
        fun `is the seller's main one when the buyer accepts none`() {
            // given
            val (account, address) = aSeller(Languages.of(listOf(EN, PT)))
            wines.aPublishedWine(
                account,
                name =
                    wines.aText(
                        PT to "Vinhas Velhas",
                        EN to "Old Vines",
                    ),
            )

            // when
            val listed = list(address)

            // then
            listed.language shouldBe EN
            listed.value.items
                .single()
                .name shouldBe "Old Vines"
        }

        @Test
        fun `is the seller's one language, whatever the buyer asks`() {
            // given
            val (account, address) = aSeller()
            wines.aPublishedWine(account)

            // when
            val listed = list(address, accepted = listOf(EN))

            // then
            listed.language shouldBe PT
            listed.value.items
                .single()
                .name shouldBe "Vinhas Velhas"
        }

        @Test
        fun `is said even when no wine shows`() {
            // given
            val (_, address) = aSeller(Languages.of(listOf(PT, EN)))

            // when
            val listed = list(address, accepted = listOf(EN))

            // then
            listed.language shouldBe EN
            listed.value.items.shouldBeEmpty()
        }

        @Test
        fun `falls back to the seller's other language for a text missing in it`() {
            // given
            val (account, address) = aSeller(Languages.of(listOf(PT, EN)))
            wines.aPublishedWine(
                account,
                name = wines.aText(PT to "Vinhas Velhas"),
                notes = wines.aText(PT to "Fruta preta"),
                offers = listOf(wines.anOffer().copy(label = wines.aText(PT to "Caixa"))),
            )

            // when
            val listed = list(address, accepted = listOf(EN))

            // then
            listed.language shouldBe EN
            with(listed.value.items.single()) {
                name shouldBe "Vinhas Velhas"
                notes shouldBe "Fruta preta"
                offers.single().label shouldBe "Caixa"
            }
        }

        @Test
        fun `never shows a text in a language the seller removed`() {
            // given
            val (account, address) = aSeller(Languages.of(listOf(PT, EN)))
            wines.aPublishedWine(
                account,
                name = wines.aText(PT to "Vinhas Velhas", EN to "Old Vines"),
                notes = wines.aText(EN to "Black fruit"),
                offers = listOf(wines.anOffer().copy(label = wines.aText(EN to "Case"))),
            )
            accountRows.rewriteLanguagesIn(account, listOf("pt" to 1))

            // when
            val listed = list(address, accepted = listOf(EN))

            // then
            listed.language shouldBe PT
            with(listed.value.items.single()) {
                name shouldBe "Vinhas Velhas"
                notes.shouldBeNull()
                offers.single().label.shouldBeNull()
            }
        }

        @Test
        fun `shows a name left only in a removed language in that language`() {
            // given
            val (account, address) = aSeller(Languages.of(listOf(PT, EN)))
            wines.aPublishedWine(account, name = wines.aText(EN to "Old Vines"))
            accountRows.rewriteLanguagesIn(account, listOf("pt" to 1))

            // when
            val listed = list(address)

            // then
            listed.value.items
                .single()
                .name shouldBe "Old Vines"
        }
    }

    @Nested
    inner class `Refuses as seller not found` {
        @Test
        fun `an address no account has`() {
            // when
            val result = attempt { list(anAddress()) }

            // then
            refusalCode(result) shouldBe "cellar.seller.not_found"
        }

        @Test
        fun `an account with Cellar off`() {
            // given
            val address = anAddress()
            val account = accounts.anAccount(address = PublicAddress.of(address)).id
            wines.aPublishedWine(account)

            // when
            val result = attempt { list(address) }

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

    private fun facts(
        producer: String,
        region: String = "Bairrada",
        grape: String = "Baga",
    ): WineFacts =
        WineFacts(
            Producer.of(producer),
            Region.of(region),
            wines.grapes(grape),
            alcohol = Alcohol.of(135),
        )

    private fun list(
        address: String,
        page: PageRequest = FIRST_PAGE,
        accepted: List<Language> = emptyList(),
        by: Actor = AnonymousActor,
    ): InLanguage<Page<PublicWineView>> =
        ask(ListSellerWines.Query(address, page, null, null, null, null, accepted), by = by)

    private fun filtered(
        address: String,
        producer: String? = null,
        region: String? = null,
        grape: String? = null,
    ): InLanguage<Page<PublicWineView>> =
        ask(
            ListSellerWines.Query(address, FIRST_PAGE, producer, region, grape, null, emptyList()),
            by = AnonymousActor,
        )

    private fun byIds(
        address: String,
        ids: Set<ListingId>,
        region: String? = null,
        page: PageRequest = FIRST_PAGE,
    ): Page<PublicWineView> =
        ask(
            ListSellerWines.Query(address, page, null, region, null, ids, emptyList()),
            by = AnonymousActor,
        ).value

    private companion object {
        val FIRST_PAGE = PageRequest(null, limit = 50, count = false)
    }
}
