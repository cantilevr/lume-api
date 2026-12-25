package com.lumeserve.api.cellar.internal.adapter.persistence

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.cellar.internal.core.application.port.SuggestionField
import com.lumeserve.api.cellar.internal.core.application.port.WineFilters
import com.lumeserve.api.cellar.internal.core.application.service.WineReader
import com.lumeserve.api.cellar.internal.core.domain.Alcohol
import com.lumeserve.api.cellar.internal.core.domain.Producer
import com.lumeserve.api.cellar.internal.core.domain.Region
import com.lumeserve.api.cellar.internal.core.domain.Vintage
import com.lumeserve.api.cellar.internal.core.domain.Wine
import com.lumeserve.api.cellar.internal.core.domain.WineFacts
import com.lumeserve.api.cellar.internal.core.domain.WineStatus
import com.lumeserve.api.cellar.internal.core.domain.error.CellarErrors
import com.lumeserve.api.cellar.testing.CellarFixtures
import com.lumeserve.api.cellar.testing.WineBuilder
import com.lumeserve.api.cellar.testing.WineRows
import com.lumeserve.api.platform.error.Refused
import com.lumeserve.api.platform.files.FileKeys
import com.lumeserve.api.platform.files.FileType
import com.lumeserve.api.platform.testing.IntegrationTest
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Module
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.EnumSource
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.dao.DuplicateKeyException
import java.time.Year

@IntegrationTest
@SpringBootTest
@Import(TestDatabase::class, TestClock::class, AccountFixtures::class, CellarFixtures::class)
class WineRepositoryTest(
    private val accounts: AccountBuilder,
    private val builder: WineBuilder,
    private val rows: WineRows,
    private val clock: TestClock,
    private val reader: WineReader,
) {
    @Nested
    inner class Find {
        @Test
        fun `reads a wine back with its facts, its grapes in order and its listing's id`() {
            // given
            val account = accounts.anAccount().id
            val facts =
                WineFacts(
                    Producer.of("Quinta do Crasto"),
                    Region.of("Douro"),
                    builder.grapes("Touriga Nacional", "Tinta Roriz", "Touriga Franca"),
                    Vintage.of(2019, Year.now(clock)),
                    Alcohol.of(140),
                )
            val record = builder.aWine(account, facts, status = WineStatus.PUBLISHED)

            // when
            val found = builder.load(account, record.listing.id)

            // then
            found.shouldNotBeNull() shouldBeTheSameAs record.wine
            found.listing shouldBe record.listing.id
            found.facts.grapes.values
                .map { it.value } shouldContainExactly
                listOf("Touriga Nacional", "Tinta Roriz", "Touriga Franca")
            rows.grapesIn(account, found.listing) shouldContainExactly
                listOf(0 to "Touriga Nacional", 1 to "Tinta Roriz", 2 to "Touriga Franca")
        }

        @Test
        fun `reads a draft with no facts at all`() {
            // given
            val account = accounts.anAccount().id
            val record = builder.aWine(account)

            // when
            val found = builder.load(account, record.listing.id)

            // then
            found.shouldNotBeNull() shouldBeTheSameAs record.wine
            found.facts shouldBe WineFacts()
        }

        @Test
        fun `reads the grapes by position, whatever order they were written in`() {
            // given
            val account = accounts.anAccount().id
            val wine = builder.aWine(account).listing.id
            rows.addGrapeIn(account, wine, 2, "Tinta Roriz")
            rows.addGrapeIn(account, wine, 0, "Touriga Nacional")
            rows.addGrapeIn(account, wine, 1, "Touriga Franca")

            // when
            val found = builder.load(account, wine)

            // then
            found
                .shouldNotBeNull()
                .facts.grapes.values
                .map { it.value } shouldContainExactly
                listOf("Touriga Nacional", "Touriga Franca", "Tinta Roriz")
        }

        @Test
        fun `doesn't find another account's wine`() {
            // given
            val theirs = builder.aWine(accounts.anAccount().id)
            val mine = accounts.anAccount().id

            // when
            val found = builder.load(mine, theirs.listing.id)

            // then
            found.shouldBeNull()
        }
    }

    @Nested
    inner class GrapesTwice {
        @ParameterizedTest(name = "{0} and {1}")
        @CsvSource(
            "Touriga Nacional, touriga nacional",
            "Baga, Bagá",
            "Alvarinho, ALVARINHO",
        )
        fun `refuses two grapes differing only in case or accents, past the domain's check`(
            first: String,
            second: String,
        ) {
            // given
            val account = accounts.anAccount().id
            val facts = WineFacts(grapes = builder.grapesUnchecked(first, second))

            // when
            val refused = shouldThrow<Refused> { builder.aWine(account, facts) }

            // then
            refused.code.key shouldBe CellarErrors.GRAPES_DUPLICATE
            refused.cause.shouldBeInstanceOf<DuplicateKeyException>()
            rows.idsIn(account, "wine").shouldBeEmpty()
        }

        @Test
        fun `refuses two grapes the domain tells apart but the collation holds equal`() {
            // given
            val account = accounts.anAccount().id
            val facts = WineFacts(grapes = builder.grapes("Weißburgunder", "Weissburgunder"))

            // when
            val refused = shouldThrow<Refused> { builder.aWine(account, facts) }

            // then
            refused.code.key shouldBe CellarErrors.GRAPES_DUPLICATE
        }

        @Test
        fun `keeps the same grape in two wines`() {
            // given
            val account = accounts.anAccount().id
            val first = builder.aWine(account, WineFacts(grapes = builder.grapes("Baga")))

            // when
            val second = builder.aWine(account, WineFacts(grapes = builder.grapes("baga")))

            // then
            builder.load(account, first.listing.id).shouldNotBeNull()
            builder.load(account, second.listing.id).shouldNotBeNull()
        }
    }

    @Nested
    inner class Update {
        @Test
        fun `writes the facts and raises the version, answering the stored wine`() {
            // given
            val account = accounts.anAccount().id
            val record = builder.aWine(account, WineFacts(grapes = builder.grapes("Baga")))
            val facts =
                WineFacts(
                    Producer.of("Luis Pato"),
                    Region.of("Bairrada"),
                    builder.grapes("Baga"),
                    Vintage.of(2019, Year.now(clock)),
                    Alcohol.of(135),
                )

            // when
            val updated = builder.update(account, changed(record.wine, facts))

            // then
            updated.shouldNotBeNull().version shouldBe 1
            updated.facts shouldBe facts
            builder.load(account, record.listing.id).shouldNotBeNull() shouldBeTheSameAs updated
        }

        @Test
        fun `answers none and writes nothing when the version moved on`() {
            // given
            val account = accounts.anAccount().id
            val record = builder.aWine(account)
            builder.update(account, changed(record.wine, WineFacts(Producer.of("Luis Pato"))))

            // when
            val updated =
                builder.update(account, changed(record.wine, WineFacts(Producer.of("Filipa Pato"))))

            // then
            updated.shouldBeNull()
            val stored = builder.load(account, record.listing.id).shouldNotBeNull()
            stored.facts.producer?.value shouldBe "Luis Pato"
            stored.version shouldBe 1
        }

        @Test
        fun `rewrites grapes put in another order, each at its new position`() {
            // given
            val account = accounts.anAccount().id
            val record =
                builder.aWine(account, WineFacts(grapes = builder.grapes("Baga", "Bical")))

            // when
            builder.update(
                account,
                changed(record.wine, WineFacts(grapes = builder.grapes("Bical", "Baga", "Arinto"))),
            )

            // then
            rows.grapesIn(account, record.listing.id) shouldContainExactly
                listOf(0 to "Bical", 1 to "Baga", 2 to "Arinto")
        }

        @Test
        fun `leaves the grapes' rows alone when they didn't change`() {
            // given
            val account = accounts.anAccount().id
            val record =
                builder.aWine(account, WineFacts(grapes = builder.grapes("Baga", "Bical")))
            val before = rows.idsIn(account, "wine_grape")

            // when
            builder.update(
                account,
                changed(
                    record.wine,
                    WineFacts(Producer.of("Luis Pato"), grapes = builder.grapes("Baga", "Bical")),
                ),
            )

            // then
            rows.idsIn(account, "wine_grape") shouldBe before
        }

        @Test
        fun `writes a sheet, and clears it`() {
            // given
            val account = accounts.anAccount().id
            val record = builder.aWine(account)
            val sheet = FileKeys.final(account, Module.CELLAR, FileType.PDF)

            // when
            val set =
                checkNotNull(builder.update(account, record.wine.apply { changeSheet(sheet) }))
            val stored = builder.load(account, record.listing.id)?.sheet
            val cleared = builder.update(account, set.apply { removeSheet() })

            // then
            stored shouldBe sheet
            cleared?.sheet.shouldBeNull()
            builder.load(account, record.listing.id)?.sheet.shouldBeNull()
        }

        @Test
        fun `refuses two grapes the collation holds equal`() {
            // given
            val account = accounts.anAccount().id
            val record = builder.aWine(account)
            val facts = WineFacts(grapes = builder.grapes("Weißburgunder", "Weissburgunder"))

            // when
            val refused =
                shouldThrow<Refused> { builder.update(account, changed(record.wine, facts)) }

            // then
            refused.code.key shouldBe CellarErrors.GRAPES_DUPLICATE
            refused.cause.shouldBeInstanceOf<DuplicateKeyException>()
        }

        private fun changed(
            wine: Wine,
            facts: WineFacts,
        ): Wine =
            Wine(
                wine.listing,
                wine.account,
                facts,
                wine.sheet,
                wine.status,
                wine.createdAt,
                wine.version,
            )
    }

    @Nested
    inner class PageAndCount {
        @Test
        fun `page and count find the account's wines, and agree`() {
            // given
            val account = accounts.anAccount().id
            builder.aWine(account)
            builder.aWine(account)

            // when
            val (page, count) = builder.pageAndCount(account, given = account)

            // then
            page.items.map { it.account }.distinct() shouldContainExactly listOf(account)
            count shouldBe page.items.size.toLong()
            count shouldBe 2
        }

        @Test
        fun `page and count filter by the account given, not only the transaction's`() {
            // given
            val account = accounts.anAccount().id
            builder.aWine(account)
            builder.aWine(account, status = WineStatus.PUBLISHED)
            val other = accounts.anAccount().id

            // when
            val (page, count) = builder.pageAndCount(account, given = other)

            // then
            page.items.shouldBeEmpty()
            count shouldBe 0
        }
    }

    @Nested
    inner class Suggest {
        @ParameterizedTest(name = "{0}")
        @EnumSource(SuggestionField::class)
        fun `suggests none of another account's producers, regions or grapes`(
            field: SuggestionField,
        ) {
            // given
            val account = accounts.anAccount().id
            builder.aWine(account, startingWithT())
            val other = accounts.anAccount().id

            // when
            val own = builder.suggest(account, given = account, field, "T")
            val suggested = builder.suggest(account, given = other, field, "T")

            // then
            own.shouldNotBeEmpty()
            suggested.shouldBeEmpty()
        }

        private fun startingWithT(): WineFacts =
            WineFacts(
                Producer.of("Tiago Cabaço"),
                Region.of("Trás-os-Montes"),
                builder.grapes("Touriga Nacional"),
            )
    }

    @Nested
    inner class Filters {
        @Test
        fun `reads none of another account's published wines`() {
            // given
            val account = accounts.anAccount().id
            builder.aPublishedWine(account)
            val other = accounts.anAccount().id

            // when
            val own = builder.filters(account, given = account)
            val filters = builder.filters(account, given = other)

            // then
            own.producers.shouldNotBeEmpty()
            filters shouldBe WineFilters(emptyList(), emptyList(), emptyList())
        }
    }

    @Nested
    inner class CountPublished {
        @Test
        fun `counts the published wines among the ids, leaving out drafts and wines not named`() {
            // given
            val account = accounts.anAccount().id
            val published = builder.aPublishedWine(account)
            val other = builder.aPublishedWine(account)
            val draft = builder.aWine(account)
            builder.aPublishedWine(account)

            // when
            val count =
                builder.countPublished(
                    account,
                    given = account,
                    listOf(published, other, draft).map { it.listing.id },
                )

            // then
            count shouldBe 2
        }

        @Test
        fun `counts none of another account's wines`() {
            // given
            val account = accounts.anAccount().id
            val published = builder.aPublishedWine(account)
            val other = accounts.anAccount().id

            // when
            val count = builder.countPublished(account, given = other, listOf(published.listing.id))

            // then
            count shouldBe 0
        }

        @Test
        fun `answers 0 for no ids`() {
            // given
            val account = accounts.anAccount().id
            builder.aPublishedWine(account)

            // when
            val count = builder.countPublished(account, given = account, emptyList())

            // then
            count shouldBe 0
        }
    }

    @Nested
    inner class SheetKeys {
        @Test
        fun `answers the account's wines' sheets, once each, and no other account's`() {
            // given
            val account = accounts.anAccount().id
            val sheet = FileKeys.final(account, Module.CELLAR, FileType.PDF)
            val other = FileKeys.final(account, Module.CELLAR, FileType.PDF)
            builder.aWine(account, sheet = sheet)
            builder.aWine(account, sheet = sheet)
            builder.aWine(account, sheet = other)
            builder.aWine(account)
            val elsewhere = accounts.anAccount().id
            builder.aWine(elsewhere, sheet = FileKeys.final(elsewhere, Module.CELLAR, FileType.PDF))

            // when
            val keys = reader.filesInUse(account)

            // then
            keys shouldBe setOf(sheet, other)
        }
    }

    @Nested
    inner class Delete {
        @Test
        fun `deletes the wine where its version matches, with its grapes`() {
            // given
            val account = accounts.anAccount().id
            val record = builder.aWine(account, WineFacts(grapes = builder.grapes("Baga", "Bical")))

            // when
            val deleted = builder.delete(account, record.listing.id, 0)

            // then
            deleted shouldBe true
            builder.load(account, record.listing.id).shouldBeNull()
            rows.grapesIn(account, record.listing.id).shouldBeEmpty()
        }

        @Test
        fun `answers false and deletes nothing when the version isn't the wine's`() {
            // given
            val account = accounts.anAccount().id
            val record = builder.aWine(account, WineFacts(grapes = builder.grapes("Baga")))

            // when
            val deleted = builder.delete(account, record.listing.id, 1)

            // then
            deleted shouldBe false
            builder.load(account, record.listing.id).shouldNotBeNull()
            rows.grapesIn(account, record.listing.id) shouldContainExactly listOf(0 to "Baga")
        }

        @Test
        fun `doesn't delete another account's wine`() {
            // given
            val account = accounts.anAccount().id
            val other = accounts.anAccount().id
            val theirs = builder.aWine(other)

            // when
            val deleted = builder.delete(account, theirs.listing.id, 0)

            // then
            deleted shouldBe false
            builder.load(other, theirs.listing.id).shouldNotBeNull()
        }
    }

    @Nested
    inner class ProducersAlike {
        @Test
        fun `answers the places of the producers the collation holds equal, in order`() {
            // given
            val account = accounts.anAccount().id
            val others =
                listOf("Weisswein", "Luis Pato", "WEISSWEIN", "Weißwein").map {
                    checkNotNull(Producer.of(it))
                }

            // when
            val alike =
                builder.producersAlike(
                    account,
                    checkNotNull(Producer.of("weißwein")),
                    others,
                )

            // then
            alike shouldContainExactly listOf(0, 2, 3)
        }
    }

    @Nested
    inner class GrapesAlike {
        @Test
        fun `holds two grapes alike when the collation holds them equal`() {
            // given
            val account = accounts.anAccount().id

            // when
            val alike =
                builder.grapesAlike(
                    account,
                    builder.grapes("Baga", "Weißburgunder", "Weissburgunder"),
                )

            // then
            alike shouldBe true
        }

        @Test
        fun `holds none alike among different grapes, or one`() {
            // given
            val account = accounts.anAccount().id

            // when
            val different =
                builder.grapesAlike(
                    account,
                    builder.grapes("Baga", "Bical", "Touriga Nacional"),
                )
            val one = builder.grapesAlike(account, builder.grapes("Baga"))

            // then
            different shouldBe false
            one shouldBe false
        }
    }

    @Nested
    inner class FindSame {
        private fun aWine(
            account: AccountId,
            producer: String,
            vintage: Int?,
            region: String? = null,
        ) = builder.aWine(
            account,
            WineFacts(
                Producer.of(producer),
                Region.of(region),
                vintage = vintage?.let(Vintage::stored),
            ),
        )

        private fun producer(name: String) = checkNotNull(Producer.of(name))

        @Test
        fun `finds the account's wines by producer, case and accents ignored, and vintage`() {
            // given
            val account = accounts.anAccount().id
            val douro = aWine(account, "Quinta do Côtto", 2019, "Douro")
            val bairrada = aWine(account, "QUINTA DO COTTO", 2019, "Bairrada")
            aWine(account, "Quinta do Côtto", 2020)
            aWine(account, "Quinta do Crasto", 2019)

            // when
            val found =
                builder.findSame(
                    account,
                    account,
                    producer("quinta do cotto"),
                    Vintage.stored(2019),
                )

            // then
            found shouldContainExactly listOf(bairrada.listing.id, douro.listing.id)
        }

        @Test
        fun `two wines without a vintage match, and none matches one with a vintage`() {
            // given
            val account = accounts.anAccount().id
            val tawny = aWine(account, "Ramos Pinto", null)
            aWine(account, "Ramos Pinto", 2019)

            // when
            val found = builder.findSame(account, account, producer("Ramos Pinto"), null)

            // then
            found shouldContainExactly listOf(tawny.listing.id)
        }

        @Test
        fun `leaves out the wine given as except, so a wine is never its own twin`() {
            // given
            val account = accounts.anAccount().id
            val wine = aWine(account, "Luis Pato", 2019)

            // when
            val found =
                builder.findSame(
                    account,
                    account,
                    producer("Luis Pato"),
                    Vintage.stored(2019),
                    except = wine.listing.id,
                )

            // then
            found.shouldBeEmpty()
        }

        @Test
        fun `finds none of another account's wines, even in a transaction that could see them`() {
            // given
            val account = accounts.anAccount().id
            val other = accounts.anAccount().id
            aWine(other, "Luis Pato", 2019)

            // when
            val asked =
                builder.findSame(
                    other,
                    account,
                    producer("Luis Pato"),
                    Vintage.stored(2019),
                )
            val seen =
                builder.findSame(
                    account,
                    account,
                    producer("Luis Pato"),
                    Vintage.stored(2019),
                )

            // then
            asked.shouldBeEmpty()
            seen.shouldBeEmpty()
        }
    }

    private infix fun Wine.shouldBeTheSameAs(expected: Wine) {
        listing shouldBe expected.listing
        account shouldBe expected.account
        facts shouldBe expected.facts
        status shouldBe expected.status
        createdAt shouldBe expected.createdAt
        version shouldBe expected.version
    }
}
