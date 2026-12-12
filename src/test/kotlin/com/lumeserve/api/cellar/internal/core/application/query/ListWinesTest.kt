package com.lumeserve.api.cellar.internal.core.application.query

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.account.testing.AccountRows
import com.lumeserve.api.cellar.internal.core.application.port.WineQuery
import com.lumeserve.api.cellar.internal.core.application.view.WineView
import com.lumeserve.api.cellar.internal.core.domain.Producer
import com.lumeserve.api.cellar.internal.core.domain.Region
import com.lumeserve.api.cellar.internal.core.domain.Vintage
import com.lumeserve.api.cellar.internal.core.domain.WineFacts
import com.lumeserve.api.cellar.internal.core.domain.WineStatus
import com.lumeserve.api.cellar.testing.CellarFixtures
import com.lumeserve.api.cellar.testing.WineBuilder
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.TestPerson
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.files.FileKeys
import com.lumeserve.api.platform.files.FileType
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.FakeFileStore
import com.lumeserve.api.platform.testing.fixtures.attempt
import com.lumeserve.api.platform.testing.fixtures.refusalCode
import com.lumeserve.api.platform.web.Cursor
import com.lumeserve.api.platform.web.Page
import com.lumeserve.api.platform.web.PageRequest
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language.EN
import com.lumeserve.api.shared.Language.PT
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.Module
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import java.time.Clock
import java.time.Year

@Import(AccountFixtures::class, IdentityFixtures::class, CellarFixtures::class)
class ListWinesTest(
    dispatcher: Dispatcher,
    clock: Clock,
    private val accounts: AccountBuilder,
    private val accountRows: AccountRows,
    private val people: PersonBuilder,
    private val wines: WineBuilder,
    private val files: FakeFileStore,
) : UseCaseTest(dispatcher, clock) {
    @Nested
    inner class `An owner` {
        @Test
        fun `sorts by producer, region and vintage, case and accents ignored, empty last`() {
            // given
            val (account, owner) = aSeller()
            theListedWines(account)

            // when
            val page = list(account, owner)

            // then
            page.items.map { Triple(it.producer, it.region, it.vintage) } shouldContainExactly
                LIST_ORDER
            page.next.shouldBeNull()
            page.total.shouldBeNull()
        }

        @Test
        fun `pages one at a time through equal and empty values, none skipped or repeated`() {
            // given
            val (account, owner) = aSeller()
            theListedWines(account)

            // when
            val paged = mutableListOf<WineView>()
            var after: Cursor? = null
            var pages = 0
            do {
                val page = list(account, owner, PageRequest(after, limit = 1, count = false))
                paged += page.items
                after = page.next
                pages++
            } while (after != null && pages <= LIST_ORDER.size)

            // then
            paged.map { Triple(it.producer, it.region, it.vintage) } shouldContainExactly
                LIST_ORDER
        }

        @Test
        fun `answers each wine whole, its grapes in order, its offers and what it's missing`() {
            // given
            val (account, owner) = aSeller()
            val facts =
                WineFacts(
                    producer = Producer.of("Luis Pato"),
                    grapes = wines.grapes("Baga", "Touriga Nacional"),
                )
            val record =
                wines.aWine(
                    account,
                    facts,
                    name = wines.aText(PT to "Vinhas Velhas"),
                    offers = listOf(wines.anOffer(units = 6, cents = 6900)),
                )

            // when
            val page = list(account, owner)

            // then
            val view = page.items.single()
            view.id shouldBe record.listing.id
            view.grapes shouldContainExactly listOf("Baga", "Touriga Nacional")
            view.name?.values shouldBe mapOf(PT to "Vinhas Velhas")
            view.offers.map { Triple(it.volumeMl, it.units, it.price.cents) } shouldContainExactly
                listOf(Triple(750, 6, 6900L))
            view.status shouldBe WineStatus.DRAFT
            view.missing shouldContainExactly listOf("alcohol")
            view.sheetUrl.shouldBeNull()
            view.version shouldBe 0
        }

        @Test
        fun `reads only the drafts, or only the published wines`() {
            // given
            val (account, owner) = aSeller()
            val draft = wines.aWine(account)
            val published = wines.aWine(account, status = WineStatus.PUBLISHED)

            // when
            val drafts = list(account, owner, query = WineQuery(WineStatus.DRAFT))
            val publishedOnly = list(account, owner, query = WineQuery(WineStatus.PUBLISHED))

            // then
            drafts.items.map { it.id } shouldContainExactly listOf(draft.listing.id)
            publishedOnly.items.map { it.id } shouldContainExactly listOf(published.listing.id)
        }

        @Test
        fun `answers the total when asked, of the wines the status matches`() {
            // given
            val (account, owner) = aSeller()
            repeat(3) { wines.aWine(account) }
            wines.aWine(account, status = WineStatus.PUBLISHED)

            // when
            val page =
                list(
                    account,
                    owner,
                    PageRequest(null, limit = 2, count = true),
                    WineQuery(WineStatus.DRAFT),
                )

            // then
            page.items.size shouldBe 2
            page.next.shouldNotBeNull()
            page.total shouldBe 3
        }

        @Test
        fun `reads a whole producer or region's wines, case and accents ignored, never a prefix`() {
            // given
            val (account, owner) = aSeller()
            theListedWines(account)
            aWineOf(account, "Alvaro Castro Filhos", "Douro Superior", null)

            // when
            val byProducer = list(account, owner, query = WineQuery(producer = "ALVARO CASTRO"))
            val byRegion = list(account, owner, query = WineQuery(region = "dão"))

            // then
            byProducer.items.map { Triple(it.producer, it.region, it.vintage) } shouldContainExactly
                listOf(
                    Triple("Alvaro Castro", "dao", 2012),
                    Triple("álvaro castro", "Dão", 2015),
                    Triple("Alvaro Castro", null, 2010),
                )
            byRegion.items.map { Triple(it.producer, it.region, it.vintage) } shouldContainExactly
                listOf(Triple("Alvaro Castro", "dao", 2012), Triple("álvaro castro", "Dão", 2015))
        }

        @Test
        fun `reads the wines with a grape among theirs, case and accents ignored, not a prefix`() {
            // given
            val (account, owner) = aSeller()
            val blend =
                wines.aWine(account, WineFacts(grapes = wines.grapes("Baga", "Touriga Nacional")))
            wines.aWine(account, WineFacts(grapes = wines.grapes("Touriga Franca")))
            wines.aWine(account, WineFacts(grapes = wines.grapes("Touriga Nacional Clone")))

            // when
            val nacional = list(account, owner, query = WineQuery(grape = "touriga nacional"))
            val baga = list(account, owner, query = WineQuery(grape = "BAGA"))
            val touriga = list(account, owner, query = WineQuery(grape = "Touriga"))

            // then
            nacional.items.map { it.id } shouldContainExactly listOf(blend.listing.id)
            nacional.items.single().grapes shouldContainExactly listOf("Baga", "Touriga Nacional")
            baga.items.map { it.id } shouldContainExactly listOf(blend.listing.id)
            touriga.items.shouldBeEmpty()
        }

        @Test
        fun `combines the filters with the status, the total counting the same wines`() {
            // given
            val (account, owner) = aSeller()
            val grapes = wines.grapes("Baga")
            val douro = WineFacts(producer = Producer.of("Niepoort"), region = Region.of("Douro"))
            val wanted =
                wines.aWine(
                    account,
                    douro.copy(grapes = grapes),
                    status = WineStatus.PUBLISHED,
                )
            wines.aWine(account, douro.copy(grapes = grapes))
            wines.aWine(
                account,
                douro.copy(grapes = wines.grapes("Rufete")),
                status = WineStatus.PUBLISHED,
            )
            wines.aWine(
                account,
                douro.copy(region = Region.of("Bairrada"), grapes = grapes),
                status = WineStatus.PUBLISHED,
            )
            wines.aWine(
                account,
                douro.copy(producer = Producer.of("Luis Pato"), grapes = grapes),
                status = WineStatus.PUBLISHED,
            )

            // when
            val page =
                list(
                    account,
                    owner,
                    PageRequest(null, limit = 50, count = true),
                    WineQuery(
                        WineStatus.PUBLISHED,
                        producer = "niepoort",
                        region = "douro",
                        grape = "baga",
                    ),
                )

            // then
            page.items.map { it.id } shouldContainExactly listOf(wanted.listing.id)
            page.total shouldBe 1
        }

        @Test
        fun `pages through a filter, none skipped or repeated`() {
            // given
            val (account, owner) = aSeller()
            theListedWines(account)
            val query = WineQuery(producer = "alvaro castro")

            // when
            val first = list(account, owner, PageRequest(null, limit = 2, count = false), query)
            val second =
                list(account, owner, PageRequest(first.next, limit = 2, count = false), query)

            // then
            (first.items + second.items).map { it.vintage } shouldContainExactly
                listOf(2012, 2015, 2010)
            second.next.shouldBeNull()
        }

        @Test
        fun `answers every translation, those in a language the account no longer has included`() {
            // given
            val (account, owner) = aSeller(Languages.of(listOf(PT, EN)))
            wines.aWine(
                account,
                name = wines.aText(PT to "Vinhas Velhas", EN to "Old Vines"),
                notes = wines.aText(EN to "Black fruit"),
                offers = listOf(wines.anOffer().copy(label = wines.aText(EN to "Case"))),
            )
            accountRows.rewriteLanguagesIn(account, listOf("pt" to 1))

            // when
            val view = list(account, owner).items.single()

            // then
            view.name?.values shouldBe mapOf(PT to "Vinhas Velhas", EN to "Old Vines")
            view.notes?.values shouldBe mapOf(EN to "Black fruit")
            view.offers
                .single()
                .label
                ?.values shouldBe mapOf(EN to "Case")
        }

        @Test
        fun `answers each wine's photo's public URL, and none for a wine without one`() {
            // given
            val (account, owner) = aSeller()
            val photo = FileKeys.final(account, Module.LISTING, FileType.PNG)
            wines.aWine(account, WineFacts(producer = Producer.of("A")), photo = photo)
            wines.aWine(account, WineFacts(producer = Producer.of("B")))

            // when
            val views = list(account, owner).items

            // then
            views.map { it.photoUrl } shouldContainExactly
                listOf(files.publicUrl(photo).toString(), null)
        }

        @Test
        fun `answers each wine's sheet's public URL, and none for a wine without one`() {
            // given
            val (account, owner) = aSeller()
            val sheet = FileKeys.final(account, Module.CELLAR, FileType.PDF)
            wines.aWine(account, WineFacts(producer = Producer.of("A")), sheet = sheet)
            wines.aWine(account, WineFacts(producer = Producer.of("B")))

            // when
            val views = list(account, owner).items

            // then
            views.map { it.sheetUrl } shouldContainExactly
                listOf(files.publicUrl(sheet).toString(), null)
        }

        @Test
        fun `reads none of another account's wines`() {
            // given
            val (account, owner) = aSeller()
            val (other, _) = aSeller()
            wines.aWine(other)

            // when
            val page = list(account, owner, PageRequest(null, limit = 50, count = true))

            // then
            page.items.shouldBeEmpty()
            page.total shouldBe 0
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `a cursor from another status, as an invalid cursor on after`() {
            // given
            val (account, owner) = aSeller()
            repeat(2) { wines.aWine(account) }
            val next = list(account, owner, PageRequest(null, limit = 1, count = false)).next

            // when
            val refused =
                shouldThrow<Invalid> {
                    list(
                        account,
                        owner,
                        PageRequest(next, limit = 1, count = false),
                        WineQuery(WineStatus.DRAFT),
                    )
                }

            // then
            refused.errors.map { it.field to it.code.key } shouldContainExactly
                listOf("after" to PlatformErrors.PAGING_CURSOR_INVALID)
        }

        @Test
        fun `a cursor from other filters, as an invalid cursor on after`() {
            // given
            val (account, owner) = aSeller()
            theListedWines(account)
            val douro = WineQuery(region = "Douro")
            val next = list(account, owner, PageRequest(null, limit = 1, count = false), douro).next

            // when
            val others =
                listOf(
                    WineQuery(),
                    WineQuery(region = "douro"),
                    WineQuery(region = "Douro", producer = "Quinta do Crasto"),
                    WineQuery(producer = "Douro"),
                    WineQuery(grape = "Douro"),
                ).map { query ->
                    shouldThrow<Invalid> {
                        list(account, owner, PageRequest(next, limit = 1, count = false), query)
                    }
                }

            // then
            others.forEach { refused ->
                refused.errors.map { it.field to it.code.key } shouldContainExactly
                    listOf("after" to PlatformErrors.PAGING_CURSOR_INVALID)
            }
        }

        @Test
        fun `with Cellar off, as product off`() {
            // given
            val account = accounts.anAccount().id
            val owner = people.anOwner(account)

            // when
            val result = attempt { list(account, owner) }

            // then
            refusalCode(result) shouldBe "product.off"
        }

        @Test
        fun `without cellar wines list, as access denied`() {
            // given
            val (account, _) = aSeller()
            val stranger = people.aPerson()

            // when
            val result = attempt { list(account, stranger) }

            // then
            refusalCode(result) shouldBe "access.denied"
        }
    }

    private fun aSeller(languages: Languages = Languages.DEFAULT): Pair<AccountId, TestPerson> {
        val account = accounts.anAccount(products = setOf(Module.CELLAR), languages = languages).id
        return account to people.anOwner(account)
    }

    private fun theListedWines(account: AccountId) {
        aWineOf(account, null, null, null)
        aWineOf(account, "Quinta do Crasto", "Douro", null)
        aWineOf(account, "Quinta do Crasto", "Douro", 2019)
        aWineOf(account, "Alvaro Castro", null, 2010)
        aWineOf(account, null, "Douro", null)
        aWineOf(account, "álvaro castro", "Dão", 2015)
        aWineOf(account, "Alvaro Castro", "dao", 2012)
    }

    private fun aWineOf(
        account: AccountId,
        producer: String?,
        region: String?,
        vintage: Int?,
    ) = wines.aWine(
        account,
        WineFacts(
            producer = Producer.of(producer),
            region = Region.of(region),
            vintage = vintage?.let { Vintage.of(it, Year.of(2026)) },
        ),
    )

    private fun list(
        account: AccountId,
        by: TestPerson,
        page: PageRequest = PageRequest(null, limit = 50, count = false),
        query: WineQuery = WineQuery(),
    ): Page<WineView> = ask(ListWines.Query(account, page, query), by = by.actor)

    private companion object {
        val LIST_ORDER =
            listOf(
                Triple("Alvaro Castro", "dao", 2012),
                Triple("álvaro castro", "Dão", 2015),
                Triple("Alvaro Castro", null, 2010),
                Triple("Quinta do Crasto", "Douro", 2019),
                Triple("Quinta do Crasto", "Douro", null),
                Triple(null, "Douro", null),
                Triple(null, null, null),
            )
    }
}
