package com.lumeserve.api.cellar.internal.core.application.command

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.cellar.events.WineAdded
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
import com.lumeserve.api.listing.ListingCodes
import com.lumeserve.api.listing.NewListing
import com.lumeserve.api.listing.NewOffer
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.ErrorCode
import com.lumeserve.api.platform.error.FieldError
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.event.eventually
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.testing.fixtures.attempt
import com.lumeserve.api.platform.testing.fixtures.refusalCode
import com.lumeserve.api.platform.testing.fixtures.refusalParams
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language.EN
import com.lumeserve.api.shared.Language.PT
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.ListingId
import com.lumeserve.api.shared.Module
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.context.annotation.Import
import org.springframework.test.context.event.ApplicationEvents
import org.springframework.test.context.event.RecordApplicationEvents
import java.time.Clock
import java.time.Year
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@RecordApplicationEvents
@Import(AccountFixtures::class, IdentityFixtures::class, CellarFixtures::class, CommandRows::class)
class AddWineTest(
    dispatcher: Dispatcher,
    private val clock: Clock,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val wines: WineBuilder,
    private val rows: WineRows,
    private val commands: CommandRows,
) : UseCaseTest(dispatcher, clock) {
    @Nested
    inner class `An owner` {
        @Test
        fun `adds a draft with its facts and listing, logged under its name`() {
            // given
            val (account, owner) = aSeller()
            val id = CommandId.new(clock)
            val facts =
                WineFacts(
                    producer = Producer.of("Luis Pato"),
                    region = Region.of("Bairrada"),
                    grapes = wines.grapes("Baga", "Touriga Nacional"),
                    vintage = Vintage.of(2019, Year.of(2026)),
                    alcohol = Alcohol.of(135),
                )

            // when
            val view =
                send(
                    AddWine.Command(
                        account,
                        facts,
                        NewListing(
                            wines.aText(PT to "Vinhas Velhas"),
                            wines.aText(PT to "Fruta preta"),
                            listOf(wines.anOffer(), wines.anOffer(units = 6, cents = 6900)),
                        ),
                    ),
                    by = owner.actor,
                    commandId = id,
                )

            // then
            view.status shouldBe WineStatus.DRAFT
            view.producer shouldBe "Luis Pato"
            view.region shouldBe "Bairrada"
            view.grapes shouldContainExactly listOf("Baga", "Touriga Nacional")
            view.vintage shouldBe 2019
            view.alcohol shouldBe 135
            view.name?.values shouldBe mapOf(PT to "Vinhas Velhas")
            view.notes?.values shouldBe mapOf(PT to "Fruta preta")
            view.offers.map { Triple(it.volumeMl, it.units, it.price.cents) } shouldContainExactly
                listOf(Triple(750, 1, 1250L), Triple(750, 6, 6900L))
            view.photoUrl.shouldBeNull()
            view.sheetUrl.shouldBeNull()
            view.missing.shouldBeEmpty()
            view.version shouldBe 0
            wines.load(account, view.id)?.facts shouldBe facts
            commands.logged(account, id)?.name shouldBe "cellar:wines:add"
            commands.changes(account).filter { it.command == id }.map { it.table } shouldContainAll
                listOf("cellar.wine", "cellar.wine_grape", "listing.listing", "listing.offer")
        }

        @Test
        fun `adds an empty draft, missing everything a published wine needs`() {
            // given
            val (account, owner) = aSeller()

            // when
            val view = add(account, owner)

            // then
            view.status shouldBe WineStatus.DRAFT
            view.missing shouldContainExactly listOf("producer", "alcohol", "name", "offers")
            view.grapes.shouldBeEmpty()
            view.offers.shouldBeEmpty()
            wines.load(account, view.id)?.status shouldBe WineStatus.DRAFT
        }

        @Test
        fun `counts a name in the account's second language`() {
            // given
            val (account, owner) = aSeller(Languages.of(listOf(PT, EN)))

            // when
            val view =
                add(account, owner, NewListing(wines.aText(EN to "Old Vines"), null, emptyList()))

            // then
            view.missing shouldContainExactly listOf("producer", "alcohol", "offers")
        }

        @Test
        fun `answers a retry with the same id with the wine it added, texts included`() {
            // given
            val (account, owner) = aSeller()
            val id = CommandId.new(clock)
            val label =
                NewOffer(
                    wines.aText(PT to "Caixa"),
                    wines.anOffer().quantity,
                    6,
                    wines.anOffer().price,
                )
            val command =
                AddWine.Command(
                    account,
                    WineFacts(producer = Producer.of("Luis Pato")),
                    NewListing(
                        wines.aText(PT to "Vinhas Velhas"),
                        wines.aText(PT to "Fruta preta"),
                        listOf(label),
                    ),
                )
            val first = send(command, by = owner.actor, commandId = id)

            // when
            val retried = send(command, by = owner.actor, commandId = id)

            // then
            retried shouldBe first
            rows.idsIn(account, "wine") shouldBe setOf(first.id.value)
        }

        @Test
        fun `publishes WineAdded with the wine's id`(events: ApplicationEvents) {
            // given
            val (account, owner) = aSeller()

            // when
            val view = add(account, owner)

            // then
            events.stream(WineAdded::class.java).map { it.wine }.toList() shouldContainExactly
                listOf(view.id)
            events
                .stream(WineAdded::class.java)
                .toList()
                .single()
                .header.accountId shouldBe account
        }

        @Test
        fun `adds a wine with no producer, or no name, beside one just like it`() {
            // given
            val (account, owner) = aSeller()
            wines.aWine(account, name = wines.aText(PT to "Vinhas Velhas"))
            wines.aWine(account, LUIS_PATO_2019)

            // when
            val unnamed = add(account, owner, facts = LUIS_PATO_2019)
            val noProducer =
                add(
                    account,
                    owner,
                    NewListing(wines.aText(PT to "Vinhas Velhas"), null, emptyList()),
                )

            // then
            rows.idsIn(account, "wine") shouldContainAll
                listOf(unnamed.id.value, noProducer.id.value)
        }

        @Test
        fun `adds a wine of the same producer and vintage under another name`() {
            // given
            val (account, owner) = aSeller()
            wines.aWine(account, LUIS_PATO_2019, wines.aText(PT to "Vinhas Velhas"))

            // when
            val view = add(account, owner, named("Baga Natural"), LUIS_PATO_2019)

            // then
            wines.load(account, view.id).shouldNotBeNull()
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `a wine the account has, case and accents ignored, with its id, saving nothing`() {
            // given
            val (account, owner) = aSeller(Languages.of(listOf(PT, EN)))
            val existing =
                wines.aWine(account, LUIS_PATO_2019, wines.aText(PT to "Vinhas Velhas"))
            val id = CommandId.new(clock)

            // when
            val result =
                attempt {
                    send(
                        AddWine.Command(
                            account,
                            WineFacts(
                                producer = Producer.of("LUÍS PATO"),
                                vintage = Vintage.of(2019, Year.of(2026)),
                            ),
                            NewListing(
                                wines.aText(EN to "Old Vines", PT to "vinhas velhas"),
                                null,
                                emptyList(),
                            ),
                        ),
                        by = owner.actor,
                        commandId = id,
                    )
                }

            // then
            refusalCode(result) shouldBe "cellar.wine.duplicate"
            refusalParams(result) shouldBe mapOf("wine" to existing.listing.id.value)
            rows.idsIn(account, "wine") shouldContainExactly listOf(existing.listing.id.value)
            commands.changes(account).filter { it.command == id }.shouldBeEmpty()
        }

        @Test
        fun `a text in a language the account doesn't have, on the request's own field`() {
            // given
            val (account, owner) = aSeller()
            val english = wines.aText(EN to "Black fruit")

            // when
            val refused =
                shouldThrow<Invalid> {
                    add(
                        account,
                        owner,
                        NewListing(
                            english,
                            english,
                            listOf(
                                NewOffer(
                                    english,
                                    wines.anOffer().quantity,
                                    1,
                                    wines.anOffer().price,
                                ),
                            ),
                        ),
                    )
                }

            // then
            refused.errors shouldContainExactlyInAnyOrder
                listOf(
                    FieldError(
                        "name.en",
                        ErrorCode(ListingCodes.LANGUAGE_UNUSED),
                        mapOf("language" to "en"),
                    ),
                    FieldError(
                        "notes.en",
                        ErrorCode(ListingCodes.LANGUAGE_UNUSED),
                        mapOf("language" to "en"),
                    ),
                    FieldError(
                        "offers[0].label.en",
                        ErrorCode(ListingCodes.LANGUAGE_UNUSED),
                        mapOf("language" to "en"),
                    ),
                )
            rows.idsIn(account, "wine").shouldBeEmpty()
        }

        @Test
        fun `a third offer with no price, on offers 2 price`() {
            // given
            val (account, owner) = aSeller()
            val offers =
                listOf(wines.anOffer(), wines.anOffer(units = 6), wines.anOffer(cents = 0))

            // when
            val refused =
                shouldThrow<Invalid> { add(account, owner, NewListing(null, null, offers)) }

            // then
            refused.errors.map { it.field to it.code.key } shouldContainExactly
                listOf("offers[2].price" to ListingCodes.OFFER_PRICE_INVALID)
        }

        @Test
        fun `an offer with no units, on offers 0 units`() {
            // given
            val (account, owner) = aSeller()

            // when
            val refused =
                shouldThrow<Invalid> {
                    add(account, owner, NewListing(null, null, listOf(wines.anOffer(units = 0))))
                }

            // then
            refused.errors.map { it.field to it.code.key } shouldContainExactly
                listOf("offers[0].units" to ListingCodes.OFFER_UNITS_INVALID)
        }

        @Test
        fun `over 20 offers, on offers`() {
            // given
            val (account, owner) = aSeller()
            val offers = (1..21).map { wines.anOffer(units = it) }

            // when
            val refused =
                shouldThrow<Invalid> { add(account, owner, NewListing(null, null, offers)) }

            // then
            refused.errors.map { it.field to it.code.key } shouldContainExactly
                listOf("offers" to ListingCodes.OFFERS_TOO_MANY)
        }

        @Test
        fun `two offers alike, on offers`() {
            // given
            val (account, owner) = aSeller()
            val offers = listOf(wines.anOffer(), wines.anOffer(cents = 1500))

            // when
            val refused =
                shouldThrow<Invalid> { add(account, owner, NewListing(null, null, offers)) }

            // then
            refused.errors.map { it.field to it.code.key } shouldContainExactly
                listOf("offers" to ListingCodes.OFFER_DUPLICATE)
        }

        @Test
        fun `two grapes only the collation holds equal, as duplicate grapes`() {
            // given
            val (account, owner) = aSeller()

            // when
            val result =
                attempt {
                    add(
                        account,
                        owner,
                        facts = WineFacts(grapes = wines.grapes("Weißburgunder", "Weissburgunder")),
                    )
                }

            // then
            refusalCode(result) shouldBe "cellar.grapes.duplicate"
            rows.idsIn(account, "wine").shouldBeEmpty()
            commands.changes(account).filter { it.table.startsWith("listing.") }.shouldBeEmpty()
        }

        @Test
        fun `with Cellar off, as product off`() {
            // given
            val account = accounts.anAccount().id
            val owner = people.anOwner(account)

            // when
            val result = attempt { add(account, owner) }

            // then
            refusalCode(result) shouldBe "product.off"
        }

        @Test
        fun `without cellar wines add, as access denied`() {
            // given
            val (account, _) = aSeller()
            val stranger = people.aPerson()

            // when
            val result = attempt { add(account, stranger) }

            // then
            refusalCode(result) shouldBe "access.denied"
        }
    }

    @Nested
    @Isolated
    inner class `Racing another add` {
        @Test
        fun `two adds of the same wine at once save one and refuse the other`() {
            // given
            val (account, owner) = aSeller()
            val (other, otherOwner) = aSeller()
            val held = CountDownLatch(1)
            val release = CountDownLatch(1)
            val holder = AtomicInteger()

            // when
            val (first, second, elsewhere) =
                Executors.newFixedThreadPool(2).use { pool ->
                    val first =
                        pool.submit<ListingId> {
                            rows.addingHeld(
                                account,
                                LUIS_PATO_2019,
                                wines.aText(PT to "Vinhas Velhas"),
                                held,
                                release,
                                holder,
                            )
                        }
                    held.await(WAIT_SECONDS, TimeUnit.SECONDS) shouldBe true
                    val second =
                        pool.submit<Result<WineView>> {
                            attempt { add(account, owner, named("Vinhas Velhas"), LUIS_PATO_2019) }
                        }
                    eventually { rows.waitingBehind(holder.get()) shouldBe 1 }
                    val elsewhere = add(other, otherOwner, named("Vinhas Velhas"), LUIS_PATO_2019)
                    release.countDown()
                    Triple(first.get(), second.get(WAIT_SECONDS, TimeUnit.SECONDS), elsewhere)
                }

            // then
            refusalCode(second) shouldBe "cellar.wine.duplicate"
            refusalParams(second) shouldBe mapOf("wine" to first.value)
            rows.idsIn(account, "wine") shouldContainExactly listOf(first.value)
            rows.idsIn(other, "wine") shouldContainExactly listOf(elsewhere.id.value)
        }
    }

    private fun aSeller(languages: Languages = Languages.DEFAULT): Pair<AccountId, TestPerson> {
        val account = accounts.anAccount(products = setOf(Module.CELLAR), languages = languages).id
        return account to people.anOwner(account)
    }

    private fun add(
        account: AccountId,
        by: TestPerson,
        listing: NewListing = NewListing(null, null, emptyList()),
        facts: WineFacts = WineFacts(),
    ): WineView = send(AddWine.Command(account, facts, listing), by = by.actor)

    private fun named(name: String): NewListing =
        NewListing(wines.aText(PT to name), null, emptyList())

    private companion object {
        const val WAIT_SECONDS = 10L

        val LUIS_PATO_2019 =
            WineFacts(
                producer = Producer.of("Luis Pato"),
                vintage = Vintage.of(2019, Year.of(2026)),
            )
    }
}
