package com.lumeserve.api.cellar.internal.core.application.command

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.cellar.events.WineChanged
import com.lumeserve.api.cellar.internal.core.application.service.WineRecord
import com.lumeserve.api.cellar.internal.core.application.view.WineView
import com.lumeserve.api.cellar.internal.core.domain.Alcohol
import com.lumeserve.api.cellar.internal.core.domain.Producer
import com.lumeserve.api.cellar.internal.core.domain.Region
import com.lumeserve.api.cellar.internal.core.domain.Vintage
import com.lumeserve.api.cellar.internal.core.domain.WineFacts
import com.lumeserve.api.cellar.internal.core.domain.WineStatus
import com.lumeserve.api.cellar.testing.CellarFixtures
import com.lumeserve.api.cellar.testing.WineBuilder
import com.lumeserve.api.cellar.testing.WineRows
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.TestPerson
import com.lumeserve.api.listing.ListingApi
import com.lumeserve.api.listing.ListingCodes
import com.lumeserve.api.listing.ListingInput
import com.lumeserve.api.listing.ListingOffer
import com.lumeserve.api.listing.OfferInput
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.event.eventually
import com.lumeserve.api.platform.files.FileKeys
import com.lumeserve.api.platform.files.FileType
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.testing.fixtures.FakeFileStore
import com.lumeserve.api.platform.testing.fixtures.attempt
import com.lumeserve.api.platform.testing.fixtures.refusalCode
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language.EN
import com.lumeserve.api.shared.Language.PT
import com.lumeserve.api.shared.ListingId
import com.lumeserve.api.shared.Module
import com.lumeserve.api.shared.Money
import com.lumeserve.api.shared.OfferId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.context.annotation.Import
import org.springframework.test.context.event.ApplicationEvents
import org.springframework.test.context.event.RecordApplicationEvents
import java.time.Clock
import java.time.Year
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import com.lumeserve.api.platform.error.Refused as PlatformRefused

@RecordApplicationEvents
@Import(AccountFixtures::class, IdentityFixtures::class, CellarFixtures::class, CommandRows::class)
class ChangeWineTest(
    dispatcher: Dispatcher,
    private val clock: Clock,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val wines: WineBuilder,
    private val rows: WineRows,
    private val commands: CommandRows,
    private val listings: ListingApi,
    private val files: FakeFileStore,
) : UseCaseTest(dispatcher, clock) {
    @Nested
    inner class `An owner` {
        @Test
        fun `replaces the facts, name, notes and offers, answering the next version`() {
            // given
            val (account, owner) = aSeller()
            val record =
                wines.aWine(
                    account,
                    WineFacts(producer = Producer.of("Luis Pato"), grapes = wines.grapes("Baga")),
                    name = wines.aText(PT to "Vinhas Velhas"),
                    offers = listOf(wines.anOffer(), wines.anOffer(units = 6, cents = 6900)),
                )
            val (bottle, case) = record.listing.offers
            val facts =
                WineFacts(
                    producer = Producer.of("Filipa Pato"),
                    region = Region.of("Bairrada"),
                    grapes = wines.grapes("Touriga Nacional", "Baga"),
                    vintage = Vintage.of(2019, Year.of(2026)),
                    alcohol = Alcohol.of(125),
                )
            val id = CommandId.new(clock)

            // when
            val view =
                send(
                    ChangeWine.Command(
                        account,
                        record.listing.id,
                        0,
                        facts,
                        ListingInput(
                            wines.aText(PT to "Nossa"),
                            wines.aText(PT to "Fruta vermelha"),
                            listOf(kept(case, cents = 7500), newOffer(units = 12)),
                        ),
                    ),
                    by = owner.actor,
                    commandId = id,
                )

            // then
            view.version shouldBe 1
            view.producer shouldBe "Filipa Pato"
            view.region shouldBe "Bairrada"
            view.grapes shouldContainExactly listOf("Touriga Nacional", "Baga")
            view.vintage shouldBe 2019
            view.alcohol shouldBe 125
            view.name?.values shouldBe mapOf(PT to "Nossa")
            view.notes?.values shouldBe mapOf(PT to "Fruta vermelha")
            view.offers.map { Triple(it.volumeMl, it.units, it.price.cents) } shouldContainExactly
                listOf(Triple(750, 6, 7500L), Triple(750, 12, 1250L))
            view.offers.first().id shouldBe case.id
            view.offers.map { it.id } shouldNotContain bottle.id
            view.status shouldBe WineStatus.DRAFT
            wines.load(account, record.listing.id)?.facts shouldBe facts
            wines.load(account, record.listing.id)?.version shouldBe 1
            rows.grapesIn(account, record.listing.id) shouldContainExactly
                listOf(0 to "Touriga Nacional", 1 to "Baga")
            commands.logged(account, id)?.name shouldBe "cellar:wines:change"
        }

        @Test
        fun `clears every field left empty`() {
            // given
            val (account, owner) = aSeller()
            val record =
                wines.aWine(
                    account,
                    WineFacts(
                        producer = Producer.of("Luis Pato"),
                        grapes = wines.grapes("Baga"),
                        alcohol = Alcohol.of(135),
                    ),
                    name = wines.aText(PT to "Vinhas Velhas"),
                    notes = wines.aText(PT to "Fruta preta"),
                    offers = listOf(wines.anOffer()),
                )

            // when
            val view =
                change(account, owner, record, WineFacts(), ListingInput(null, null, emptyList()))

            // then
            view.producer.shouldBeNull()
            view.grapes.shouldBeEmpty()
            view.alcohol.shouldBeNull()
            view.name.shouldBeNull()
            view.notes.shouldBeNull()
            view.offers.shouldBeEmpty()
            view.missing shouldContainExactly listOf("producer", "alcohol", "name", "offers")
            rows.grapesIn(account, record.listing.id).shouldBeEmpty()
        }

        @Test
        fun `writes nothing and publishes nothing when nothing changed`(events: ApplicationEvents) {
            // given
            val (account, owner) = aSeller()
            val record =
                wines.aWine(
                    account,
                    WineFacts(producer = Producer.of("Luis Pato"), grapes = wines.grapes("Baga")),
                    name = wines.aText(PT to "Vinhas Velhas"),
                    offers = listOf(wines.anOffer()),
                )
            val id = CommandId.new(clock)

            // when
            val view =
                send(
                    ChangeWine.Command(
                        account,
                        record.listing.id,
                        0,
                        record.wine.facts,
                        sameListing(record),
                    ),
                    by = owner.actor,
                    commandId = id,
                )

            // then
            view.version shouldBe 0
            view.offers.map { it.id } shouldBe record.listing.offers.map { it.id }
            wines.load(account, record.listing.id)?.version shouldBe 0
            commands.changes(account).filter { it.command == id }.shouldBeEmpty()
            events.stream(WineChanged::class.java).toList().shouldBeEmpty()
        }

        @Test
        fun `publishes WineChanged with the wine's id`(events: ApplicationEvents) {
            // given
            val (account, owner) = aSeller()
            val record = wines.aWine(account)

            // when
            change(account, owner, record, WineFacts(producer = Producer.of("Luis Pato")))

            // then
            val published = events.stream(WineChanged::class.java).toList()
            published.map { it.wine } shouldContainExactly listOf(record.listing.id)
            published.single().header.accountId shouldBe account
        }

        @Test
        fun `keeps the sheet, answering its URL`() {
            // given
            val (account, owner) = aSeller()
            val sheet = FileKeys.final(account, Module.CELLAR, FileType.PDF)
            val record = wines.aWine(account, sheet = sheet)

            // when
            val view = change(account, owner, record, WineFacts(producer = Producer.of("Niepoort")))

            // then
            view.sheetUrl shouldBe files.publicUrl(sheet).toString()
            wines.load(account, record.listing.id)?.sheet shouldBe sheet
        }

        @Test
        fun `keeps a published wine published, when the change leaves it complete`() {
            // given
            val (account, owner) = aSeller()
            val record = wines.aPublishedWine(account)

            // when
            val view =
                change(
                    account,
                    owner,
                    record,
                    record.wine.facts.copy(region = null, grapes = wines.grapes()),
                    sameListing(record).copy(name = wines.aText(PT to "Reserva")),
                )

            // then
            view.status shouldBe WineStatus.PUBLISHED
            view.missing.shouldBeEmpty()
            view.version shouldBe 1
            wines.load(account, record.listing.id)?.status shouldBe WineStatus.PUBLISHED
        }

        @Test
        fun `changes the listing alone, raising the wine's version and publishing WineChanged`(
            events: ApplicationEvents,
        ) {
            // given
            val (account, owner) = aSeller()
            val record = wines.aWine(account, name = wines.aText(PT to "Vinhas Velhas"))

            // when
            val view =
                change(
                    account,
                    owner,
                    record,
                    record.wine.facts,
                    ListingInput(wines.aText(PT to "Reserva"), null, emptyList()),
                )

            // then
            view.version shouldBe 1
            view.name?.values shouldBe mapOf(PT to "Reserva")
            events.stream(WineChanged::class.java).map { it.wine }.toList() shouldContainExactly
                listOf(record.listing.id)
        }

        @Test
        fun `answers a retry with the same id with the wine it changed`() {
            // given
            val (account, owner) = aSeller()
            val record = wines.aWine(account)
            val id = CommandId.new(clock)
            val command =
                ChangeWine.Command(
                    account,
                    record.listing.id,
                    0,
                    WineFacts(producer = Producer.of("Luis Pato")),
                    ListingInput(wines.aText(PT to "Reserva"), null, listOf(newOffer())),
                )
            val first = send(command, by = owner.actor, commandId = id)

            // when
            val retried = send(command, by = owner.actor, commandId = id)

            // then
            retried shouldBe first
            wines.load(account, record.listing.id)?.version shouldBe 1
        }

        @Test
        fun `changes a wine that stays the same wine, never its own twin`() {
            // given
            val (account, owner) = aSeller()
            val record =
                wines.aWine(
                    account,
                    WineFacts(producer = Producer.of("Luis Pato")),
                    name = wines.aText(PT to "Vinhas Velhas"),
                )

            // when
            val view =
                change(
                    account,
                    owner,
                    record,
                    record.wine.facts.copy(region = Region.of("Bairrada")),
                    sameListing(record),
                )

            // then
            view.version shouldBe 1
            view.region shouldBe "Bairrada"
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `a change making the wine another's twin, with its id, saving nothing`() {
            // given
            val (account, owner) = aSeller()
            val luisPato = WineFacts(producer = Producer.of("Luis Pato"))
            val other = wines.aWine(account, luisPato, wines.aText(PT to "Vinhas Velhas"))
            val record = wines.aWine(account, luisPato, wines.aText(PT to "Baga Natural"))

            // when
            val refused =
                shouldThrow<PlatformRefused> {
                    change(
                        account,
                        owner,
                        record,
                        luisPato,
                        ListingInput(wines.aText(PT to "VINHAS VELHAS"), null, emptyList()),
                    )
                }

            // then
            refused.code.key shouldBe "cellar.wine.duplicate"
            refused.params shouldBe mapOf("wine" to other.listing.id.value)
            wines.load(account, record.listing.id)?.version shouldBe 0
            listings.get(account, record.listing.id) shouldBe record.listing
        }

        @Test
        fun `a version that isn't the wine's, as stale, saving nothing`() {
            // given
            val (account, owner) = aSeller()
            val record = wines.aWine(account)
            change(account, owner, record, WineFacts(producer = Producer.of("Luis Pato")))

            // when
            val result =
                attempt {
                    change(account, owner, record, WineFacts(producer = Producer.of("Filipa Pato")))
                }

            // then
            refusalCode(result) shouldBe "conflict.stale"
            wines
                .load(account, record.listing.id)
                ?.facts
                ?.producer
                ?.value shouldBe "Luis Pato"
        }

        @Test
        fun `a stale version even when nothing changed`() {
            // given
            val (account, owner) = aSeller()
            val record = wines.aWine(account)

            // when
            val result =
                attempt {
                    send(
                        ChangeWine.Command(
                            account,
                            record.listing.id,
                            3,
                            record.wine.facts,
                            sameListing(record),
                        ),
                        by = owner.actor,
                    )
                }

            // then
            refusalCode(result) shouldBe "conflict.stale"
        }

        @Test
        fun `a change leaving a published wine incomplete, with what's missing, saving nothing`() {
            // given
            val (account, owner) = aSeller()
            val record = wines.aPublishedWine(account)

            // when
            val refused =
                shouldThrow<PlatformRefused> {
                    change(
                        account,
                        owner,
                        record,
                        record.wine.facts.copy(producer = null),
                        ListingInput(null, wines.aText(PT to "Fruta preta"), emptyList()),
                    )
                }

            // then
            refused.code.key shouldBe "cellar.wine.incomplete"
            refused.params shouldBe mapOf("missing" to listOf("producer", "name", "offers"))
            val wine = wines.load(account, record.listing.id)
            wine?.facts shouldBe record.wine.facts
            wine?.status shouldBe WineStatus.PUBLISHED
            wine?.version shouldBe 0
            listings.get(account, record.listing.id) shouldBe record.listing
        }

        @Test
        fun `a wine the account doesn't have, as not found`() {
            // given
            val (account, owner) = aSeller()
            val theirs = wines.aWine(aSeller().first)

            // when
            val unknown =
                attempt { change(account, owner, ListingId(UUID.randomUUID()), WineFacts()) }
            val another = attempt { change(account, owner, theirs.listing.id, WineFacts()) }

            // then
            refusalCode(unknown) shouldBe "cellar.wine.not_found"
            refusalCode(another) shouldBe "cellar.wine.not_found"
        }

        @Test
        fun `an offer id the wine doesn't have, and one sent twice, on their ids`() {
            // given
            val (account, owner) = aSeller()
            val record = wines.aWine(account, offers = listOf(wines.anOffer()))
            val bottle = record.listing.offers.single()

            // when
            val refused =
                shouldThrow<Invalid> {
                    change(
                        account,
                        owner,
                        record,
                        WineFacts(),
                        ListingInput(
                            null,
                            null,
                            listOf(
                                kept(bottle),
                                kept(bottle, units = 6),
                                newOffer(units = 12).copy(id = OfferId(UUID.randomUUID())),
                            ),
                        ),
                    )
                }

            // then
            refused.errors.map { it.field to it.code.key } shouldContainExactly
                listOf(
                    "offers[1].id" to ListingCodes.OFFER_REPEATED,
                    "offers[2].id" to ListingCodes.OFFER_NOT_FOUND,
                )
        }

        @Test
        fun `tasting notes in a language the account doesn't have, on notes`() {
            // given
            val (account, owner) = aSeller()
            val record = wines.aWine(account)

            // when
            val refused =
                shouldThrow<Invalid> {
                    change(
                        account,
                        owner,
                        record,
                        WineFacts(),
                        ListingInput(null, wines.aText(EN to "Black fruit"), emptyList()),
                    )
                }

            // then
            refused.errors.map { it.field to it.code.key } shouldContainExactly
                listOf("notes.en" to ListingCodes.LANGUAGE_UNUSED)
        }

        @Test
        fun `two grapes only the collation holds equal, as duplicate grapes, saving nothing`() {
            // given
            val (account, owner) = aSeller()
            val record = wines.aWine(account, WineFacts(grapes = wines.grapes("Baga")))

            // when
            val result =
                attempt {
                    change(
                        account,
                        owner,
                        record,
                        WineFacts(grapes = wines.grapes("Weißburgunder", "Weissburgunder")),
                        ListingInput(wines.aText(PT to "Reserva"), null, emptyList()),
                    )
                }

            // then
            refusalCode(result) shouldBe "cellar.grapes.duplicate"
            rows.grapesIn(account, record.listing.id) shouldContainExactly listOf(0 to "Baga")
            listings.get(account, record.listing.id).name.shouldBeNull()
        }

        @Test
        fun `with Cellar off, as product off`() {
            // given
            val account = accounts.anAccount().id
            val owner = people.anOwner(account)

            // when
            val result =
                attempt { change(account, owner, ListingId(UUID.randomUUID()), WineFacts()) }

            // then
            refusalCode(result) shouldBe "product.off"
        }

        @Test
        fun `without cellar wines change, as access denied`() {
            // given
            val (account, _) = aSeller()
            val record = wines.aWine(account)

            // when
            val result = attempt { change(account, people.aPerson(), record, WineFacts()) }

            // then
            refusalCode(result) shouldBe "access.denied"
        }
    }

    @Nested
    @Isolated
    inner class `Racing another save` {
        @Test
        fun `a save waiting on another of the same version gets stale once the first commits`() {
            // given
            val (account, owner) = aSeller()
            val record = wines.aWine(account)
            val held = CountDownLatch(1)
            val release = CountDownLatch(1)
            val holder = AtomicInteger()

            // when
            val result =
                Executors.newFixedThreadPool(2).use { pool ->
                    val first =
                        pool.submit {
                            rows.changingHeld(
                                account,
                                record.listing.id,
                                "Luis Pato",
                                held,
                                release,
                                holder,
                            )
                        }
                    held.await(WAIT_SECONDS, TimeUnit.SECONDS) shouldBe true
                    val second =
                        pool.submit<Result<WineView>> {
                            attempt {
                                change(
                                    account,
                                    owner,
                                    record,
                                    WineFacts(producer = Producer.of("Filipa Pato")),
                                )
                            }
                        }
                    eventually { rows.waitingBehind(holder.get()) shouldBe 1 }
                    release.countDown()
                    first.get()
                    second.get(WAIT_SECONDS, TimeUnit.SECONDS)
                }

            // then
            refusalCode(result) shouldBe "conflict.stale"
            val wine = wines.load(account, record.listing.id)
            wine?.facts?.producer?.value shouldBe "Luis Pato"
            wine?.version shouldBe 1
        }
    }

    private fun aSeller(): Pair<AccountId, TestPerson> {
        val account = accounts.anAccount(products = setOf(Module.CELLAR)).id
        return account to people.anOwner(account)
    }

    private fun sameListing(record: WineRecord): ListingInput =
        ListingInput(
            record.listing.name,
            record.listing.description,
            record.listing.offers.map { kept(it) },
        )

    private fun kept(
        offer: ListingOffer,
        units: Int = offer.units,
        cents: Long = offer.price.cents,
    ): OfferInput = OfferInput(offer.id, offer.label, offer.quantity, units, Money.euros(cents))

    private fun newOffer(units: Int = 1): OfferInput {
        val offer = wines.anOffer(units = units)
        return OfferInput(null, offer.label, offer.quantity, offer.units, offer.price)
    }

    private fun change(
        account: AccountId,
        by: TestPerson,
        record: WineRecord,
        facts: WineFacts,
        listing: ListingInput = ListingInput(null, null, emptyList()),
    ): WineView = change(account, by, record.listing.id, facts, listing, record.wine.version)

    @Suppress("LongParameterList")
    private fun change(
        account: AccountId,
        by: TestPerson,
        wine: ListingId,
        facts: WineFacts,
        listing: ListingInput = ListingInput(null, null, emptyList()),
        version: Long = 0,
    ): WineView = send(ChangeWine.Command(account, wine, version, facts, listing), by = by.actor)

    private companion object {
        const val WAIT_SECONDS = 10L
    }
}
