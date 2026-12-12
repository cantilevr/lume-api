package com.lumeserve.api.cellar.internal.core.application.query

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.account.testing.AccountRows
import com.lumeserve.api.cellar.internal.core.application.view.WineView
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
import com.lumeserve.api.identity.testing.TestPerson
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.files.FileKeys
import com.lumeserve.api.platform.files.FileType
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.FakeFileStore
import com.lumeserve.api.platform.testing.fixtures.attempt
import com.lumeserve.api.platform.testing.fixtures.refusalCode
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language.EN
import com.lumeserve.api.shared.Language.PT
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.ListingId
import com.lumeserve.api.shared.Module
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import java.time.Clock
import java.time.Year
import java.util.UUID

@Import(AccountFixtures::class, IdentityFixtures::class, CellarFixtures::class)
class GetWineTest(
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
        fun `reads a published wine whole, with nothing missing`() {
            // given
            val (account, owner) = aSeller()
            val facts =
                WineFacts(
                    Producer.of("Luis Pato"),
                    Region.of("Bairrada"),
                    wines.grapes("Baga", "Touriga Nacional"),
                    Vintage.of(2019, Year.of(2026)),
                    Alcohol.of(135),
                )
            val record =
                wines.aWine(
                    account,
                    facts,
                    name = wines.aText(PT to "Vinhas Velhas"),
                    notes = wines.aText(PT to "Fruta preta"),
                    offers = listOf(wines.anOffer(), wines.anOffer(units = 6, cents = 6900)),
                    status = WineStatus.PUBLISHED,
                )

            // when
            val view = get(account, owner, record.listing.id)

            // then
            view.id shouldBe record.listing.id
            view.producer shouldBe "Luis Pato"
            view.region shouldBe "Bairrada"
            view.grapes shouldContainExactly listOf("Baga", "Touriga Nacional")
            view.vintage shouldBe 2019
            view.alcohol shouldBe 135
            view.name?.values shouldBe mapOf(PT to "Vinhas Velhas")
            view.notes?.values shouldBe mapOf(PT to "Fruta preta")
            view.offers.map { it.id } shouldContainExactly record.listing.offers.map { it.id }
            view.offers.map { Triple(it.volumeMl, it.units, it.price.cents) } shouldContainExactly
                listOf(Triple(750, 1, 1250L), Triple(750, 6, 6900L))
            view.photoUrl.shouldBeNull()
            view.sheetUrl.shouldBeNull()
            view.status shouldBe WineStatus.PUBLISHED
            view.missing.shouldBeEmpty()
            view.version shouldBe 0
        }

        @Test
        fun `answers the photo's public URL`() {
            // given
            val (account, owner) = aSeller()
            val photo = FileKeys.final(account, Module.LISTING, FileType.PNG)
            val record = wines.aWine(account, photo = photo)

            // when
            val view = get(account, owner, record.listing.id)

            // then
            view.photoUrl shouldBe files.publicUrl(photo).toString()
        }

        @Test
        fun `answers the sheet's public URL`() {
            // given
            val (account, owner) = aSeller()
            val sheet = FileKeys.final(account, Module.CELLAR, FileType.PDF)
            val record = wines.aWine(account, sheet = sheet)

            // when
            val view = get(account, owner, record.listing.id)

            // then
            view.sheetUrl shouldBe files.publicUrl(sheet).toString()
        }

        @Test
        fun `reads a draft with what it's missing`() {
            // given
            val (account, owner) = aSeller()
            val record = wines.aWine(account)

            // when
            val view = get(account, owner, record.listing.id)

            // then
            view.status shouldBe WineStatus.DRAFT
            view.missing shouldContainExactly listOf("producer", "alcohol", "name", "offers")
        }

        @Test
        fun `answers every translation, those in a language the account no longer has included`() {
            // given
            val (account, owner) = aSeller(Languages.of(listOf(PT, EN)))
            val record =
                wines.aWine(
                    account,
                    name = wines.aText(PT to "Vinhas Velhas", EN to "Old Vines"),
                    notes = wines.aText(EN to "Black fruit"),
                    offers = listOf(wines.anOffer().copy(label = wines.aText(EN to "Case"))),
                )
            accountRows.rewriteLanguagesIn(account, listOf("pt" to 1))

            // when
            val view = get(account, owner, record.listing.id)

            // then
            view.name?.values shouldBe mapOf(PT to "Vinhas Velhas", EN to "Old Vines")
            view.notes?.values shouldBe mapOf(EN to "Black fruit")
            view.offers
                .single()
                .label
                ?.values shouldBe mapOf(EN to "Case")
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `a wine that doesn't exist, as not found`() {
            // given
            val (account, owner) = aSeller()

            // when
            val result = attempt { get(account, owner, ListingId(UUID.randomUUID())) }

            // then
            refusalCode(result) shouldBe "cellar.wine.not_found"
        }

        @Test
        fun `another account's wine, as not found`() {
            // given
            val (account, owner) = aSeller()
            val (other, _) = aSeller()
            val theirs = wines.aWine(other)

            // when
            val result = attempt { get(account, owner, theirs.listing.id) }

            // then
            refusalCode(result) shouldBe "cellar.wine.not_found"
        }

        @Test
        fun `with Cellar off, as product off`() {
            // given
            val account = accounts.anAccount().id
            val owner = people.anOwner(account)
            val record = wines.aWine(account)

            // when
            val result = attempt { get(account, owner, record.listing.id) }

            // then
            refusalCode(result) shouldBe "product.off"
        }

        @Test
        fun `without cellar wines view, as access denied`() {
            // given
            val (account, _) = aSeller()
            val record = wines.aWine(account)
            val stranger = people.aPerson()

            // when
            val result = attempt { get(account, stranger, record.listing.id) }

            // then
            refusalCode(result) shouldBe "access.denied"
        }
    }

    private fun aSeller(languages: Languages = Languages.DEFAULT): Pair<AccountId, TestPerson> {
        val account = accounts.anAccount(products = setOf(Module.CELLAR), languages = languages).id
        return account to people.anOwner(account)
    }

    private fun get(
        account: AccountId,
        by: TestPerson,
        wine: ListingId,
    ): WineView = ask(GetWine.Query(account, wine), by = by.actor)
}
