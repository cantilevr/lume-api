package com.lumeserve.api.cellar.internal.core.application.command

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.cellar.events.WineAdded
import com.lumeserve.api.cellar.internal.core.application.service.NewWine
import com.lumeserve.api.cellar.internal.core.domain.Producer
import com.lumeserve.api.cellar.internal.core.domain.Vintage
import com.lumeserve.api.cellar.internal.core.domain.WineFacts
import com.lumeserve.api.cellar.internal.core.domain.WineStatus
import com.lumeserve.api.cellar.internal.core.domain.error.CellarErrors
import com.lumeserve.api.cellar.testing.CellarFixtures
import com.lumeserve.api.cellar.testing.WineBuilder
import com.lumeserve.api.cellar.testing.WineRows
import com.lumeserve.api.identity.testing.AgentBuilder
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.listing.ListingCodes
import com.lumeserve.api.listing.NewListing
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.command.CommandJson.StoredRefusal
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.ErrorCode
import com.lumeserve.api.platform.error.FieldError
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.security.AgentActor
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language.EN
import com.lumeserve.api.shared.Language.PT
import com.lumeserve.api.shared.Module
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.context.annotation.Import
import org.springframework.test.context.event.ApplicationEvents
import org.springframework.test.context.event.RecordApplicationEvents
import java.time.Clock
import java.time.Year

@RecordApplicationEvents
@Import(AccountFixtures::class, IdentityFixtures::class, CellarFixtures::class, CommandRows::class)
class AddWinesTest(
    dispatcher: Dispatcher,
    private val clock: Clock,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val agents: AgentBuilder,
    private val wines: WineBuilder,
    private val rows: WineRows,
    private val commands: CommandRows,
) : UseCaseTest(dispatcher, clock) {
    @Nested
    inner class `An owner's agent` {
        @Test
        fun `adds each wine as a draft, answering one result per wine in the order sent`(
            events: ApplicationEvents,
        ) {
            // given
            val (account, agent) = aSeller()
            val id = CommandId.new(clock)

            // when
            val results =
                send(
                    AddWines.Command(
                        account,
                        listOf(
                            aNewWine(0, "Vinhas Velhas", LUIS_PATO_2019),
                            aNewWine(1, "Baga Natural", LUIS_PATO_2019),
                            NewWine(2, WineFacts(), NewListing(null, null, emptyList())),
                        ),
                        refused = emptyList(),
                    ),
                    by = agent,
                    commandId = id,
                )

            // then
            results.map { it.index } shouldContainExactly listOf(0, 1, 2)
            val added = results.map { it.shouldBeInstanceOf<AddedWine>().wine }
            added.map { it.name?.values?.get(PT) } shouldContainExactly
                listOf("Vinhas Velhas", "Baga Natural", null)
            added.forEach {
                it.status shouldBe WineStatus.DRAFT
                it.sheetUrl.shouldBeNull()
            }
            rows.idsIn(account, "wine") shouldContainExactlyInAnyOrder added.map { it.id.value }
            events.stream(WineAdded::class.java).map { it.wine }.toList() shouldContainExactly
                added.map { it.id }
            commands.logged(account, id)?.name shouldBe "cellar:wines:add"
        }

        @Test
        fun `adds 50 wines in one call`() {
            // given
            val (account, agent) = aSeller()
            val fifty = (0 until AddWines.MAX).map { aNewWine(it, "Vinho $it", LUIS_PATO_2019) }

            // when
            val results = send(AddWines.Command(account, fifty, emptyList()), by = agent)

            // then
            results.filterIsInstance<AddedWine>() shouldHaveSize AddWines.MAX
            rows.idsIn(account, "wine") shouldHaveSize AddWines.MAX
        }

        @Test
        fun `answers a retry with the same id with the same results, refusals included`() {
            // given
            val (account, agent) = aSeller()
            val id = CommandId.new(clock)
            val command =
                AddWines.Command(
                    account,
                    listOf(
                        aNewWine(0, "Vinhas Velhas", LUIS_PATO_2019),
                        aNewWine(1, "vinhas velhas", LUIS_PATO_2019),
                    ),
                    listOf(RefusedWine(2, Invalid(listOf(VINTAGE_INVALID)))),
                )
            val first = send(command, by = agent, commandId = id)

            // when
            val retried = send(command, by = agent, commandId = id)

            // then
            retried.map(::comparable) shouldBe first.map(::comparable)
            rows.idsIn(account, "wine") shouldHaveSize 1
        }

        @Test
        fun `adds a wine the same as an earlier one that was refused`() {
            // given
            val (account, agent) = aSeller()
            val english = wines.aText(EN to "Black fruit")

            // when
            val results =
                send(
                    AddWines.Command(
                        account,
                        listOf(
                            NewWine(
                                0,
                                LUIS_PATO_2019,
                                NewListing(
                                    wines.aText(PT to "Vinhas Velhas"),
                                    english,
                                    emptyList(),
                                ),
                            ),
                            aNewWine(1, "Vinhas Velhas", LUIS_PATO_2019),
                        ),
                        emptyList(),
                    ),
                    by = agent,
                )

            // then
            results[0].shouldBeInstanceOf<RefusedWine>()
            results[1].shouldBeInstanceOf<AddedWine>()
        }
    }

    @Nested
    inner class `Each wine refused alone` {
        @Test
        fun `is answered in its place, writing nothing, and the others are added`(
            events: ApplicationEvents,
        ) {
            // given
            val (account, agent) = aSeller()
            val existing = wines.aWine(account, LUIS_PATO_2019, wines.aText(PT to "Vinhas Velhas"))
            val id = CommandId.new(clock)

            // when
            val results =
                send(
                    AddWines.Command(
                        account,
                        oneOfEachRefusal(),
                        listOf(RefusedWine(0, Invalid(listOf(VINTAGE_INVALID)))),
                    ),
                    by = agent,
                    commandId = id,
                )

            // then
            results.map { it.index } shouldContainExactly (0..6).toList()
            val refusals =
                results.filterIsInstance<RefusedWine>().associate {
                    it.index to
                        StoredRefusal.of(it.refusal)
                }
            refusals shouldBe
                mapOf(
                    0 to StoredRefusal.of(Invalid(listOf(VINTAGE_INVALID))),
                    2 to StoredRefusal.of(Invalid(listOf(NOTES_IN_ENGLISH))),
                    3 to refused(CellarErrors.GRAPES_DUPLICATE),
                    4 to refused(CellarErrors.WINE_DUPLICATE, "wine" to existing.listing.id.value),
                    5 to refused(CellarErrors.WINE_DUPLICATE, "index" to 1),
                )
            val added = results.filterIsInstance<AddedWine>()
            added.map { it.index } shouldContainExactly listOf(1, 6)
            rows.idsIn(account, "wine") shouldContainExactlyInAnyOrder
                added.map { it.wine.id.value } + existing.listing.id.value
            events.stream(WineAdded::class.java).map { it.wine }.toList() shouldContainExactly
                added.map { it.wine.id }
            commands.changes(account).filter {
                it.command == id && it.table == "listing.listing"
            } shouldHaveSize
                2
        }
    }

    @Nested
    inner class `A wine the same as an earlier one in the call` {
        @Test
        fun `is refused when the collation holds their producers equal, as two calls would be`() {
            // given
            val (account, agent) = aSeller()
            val sharpS =
                WineFacts(producer = Producer.of("Weißwein"), vintage = LUIS_PATO_2019.vintage)
            val doubleS =
                WineFacts(producer = Producer.of("Weisswein"), vintage = LUIS_PATO_2019.vintage)

            // when
            val results =
                send(
                    AddWines.Command(
                        account,
                        listOf(
                            aNewWine(0, "Riesling", sharpS),
                            aNewWine(1, "Riesling", LUIS_PATO_2019),
                            aNewWine(2, "riesling", doubleS),
                        ),
                        emptyList(),
                    ),
                    by = agent,
                )

            // then
            results.take(2).forEach { it.shouldBeInstanceOf<AddedWine>() }
            StoredRefusal.of(results[2].shouldBeInstanceOf<RefusedWine>().refusal) shouldBe
                refused(CellarErrors.WINE_DUPLICATE, "index" to 0)
        }

        @Test
        fun `is added with another vintage`() {
            // given
            val (account, agent) = aSeller()

            // when
            val results =
                send(
                    AddWines.Command(
                        account,
                        listOf(
                            aNewWine(0, "Vinhas Velhas", LUIS_PATO_2019),
                            aNewWine(1, "Vinhas Velhas", LUIS_PATO_2019.copy(vintage = null)),
                        ),
                        emptyList(),
                    ),
                    by = agent,
                )

            // then
            results.forEach { it.shouldBeInstanceOf<AddedWine>() }
        }
    }

    @Nested
    inner class `A wine refused two ways` {
        @Test
        fun `is refused as a duplicate first, as adding it alone would be`() {
            // given
            val (account, agent) = aSeller()
            val existing = wines.aWine(account, LUIS_PATO_2019, wines.aText(PT to "Vinhas Velhas"))
            val twin =
                NewWine(
                    0,
                    LUIS_PATO_2019.copy(grapes = wines.grapes("Weißburgunder", "Weissburgunder")),
                    NewListing(
                        wines.aText(PT to "Vinhas Velhas"),
                        wines.aText(EN to "Black fruit"),
                        emptyList(),
                    ),
                )

            // when
            val results = send(AddWines.Command(account, listOf(twin), emptyList()), by = agent)

            // then
            StoredRefusal.of(results.single().shouldBeInstanceOf<RefusedWine>().refusal) shouldBe
                refused(CellarErrors.WINE_DUPLICATE, "wine" to existing.listing.id.value)
        }
    }

    @Nested
    @Isolated
    inner class `A refusal while writing` {
        @Test
        fun `fails the whole command, saving nothing`() {
            // given
            val (account, agent) = aSeller()
            val id = CommandId.new(clock)

            // when
            val result =
                rows.refusingGrape(REFUSED_GRAPE).use {
                    runCatching {
                        send(
                            AddWines.Command(
                                account,
                                listOf(
                                    aNewWine(0, "Vinhas Velhas", LUIS_PATO_2019),
                                    NewWine(
                                        1,
                                        WineFacts(grapes = wines.grapes(REFUSED_GRAPE)),
                                        NewListing(null, null, emptyList()),
                                    ),
                                ),
                                emptyList(),
                            ),
                            by = agent,
                            commandId = id,
                        )
                    }
                }

            // then
            result.exceptionOrNull().shouldBeInstanceOf<IllegalStateException>()
            rows.idsIn(account, "wine").shouldBeEmpty()
            commands.changes(account).filter { it.command == id }.shouldBeEmpty()
            commands.logged(account, id)?.state shouldBe "running"
        }
    }

    @Nested
    inner class `The whole call refused` {
        @Test
        fun `with no wine, as wines required`() {
            // given
            val (account, agent) = aSeller()

            // when
            val refused =
                shouldThrow<Invalid> {
                    send(AddWines.Command(account, emptyList(), emptyList()), by = agent)
                }

            // then
            refused.errors shouldContainExactly
                listOf(FieldError("wines", ErrorCode(CellarErrors.WINES_REQUIRED)))
        }

        @Test
        fun `with over 50, refused ones counted, as wines too many, saving nothing`() {
            // given
            val (account, agent) = aSeller()
            val fifty = (0 until AddWines.MAX).map { aNewWine(it, "Vinho $it", LUIS_PATO_2019) }

            // when
            val refused =
                shouldThrow<Invalid> {
                    send(
                        AddWines.Command(
                            account,
                            fifty,
                            listOf(RefusedWine(AddWines.MAX, Invalid(listOf(VINTAGE_INVALID)))),
                        ),
                        by = agent,
                    )
                }

            // then
            refused.errors shouldContainExactly
                listOf(
                    FieldError(
                        "wines",
                        ErrorCode(CellarErrors.WINES_TOO_MANY),
                        mapOf("max" to AddWines.MAX),
                    ),
                )
            rows.idsIn(account, "wine").shouldBeEmpty()
        }
    }

    private fun aSeller(): Pair<AccountId, AgentActor> {
        val account = accounts.anAccount(products = setOf(Module.CELLAR)).id
        val owner = people.anOwner(account)
        val agent = agents.aConnection(account, owner)
        return account to AgentActor(owner.person.id, account, agent.connection.id, agent.client.id)
    }

    private fun aNewWine(
        index: Int,
        name: String,
        facts: WineFacts,
    ) = NewWine(index, facts, NewListing(wines.aText(PT to name), null, emptyList()))

    private fun oneOfEachRefusal() =
        listOf(
            aNewWine(1, "Baga Natural", LUIS_PATO_2019),
            NewWine(
                2,
                WineFacts(),
                NewListing(null, wines.aText(EN to "Black fruit"), emptyList()),
            ),
            NewWine(
                3,
                WineFacts(grapes = wines.grapes("Weißburgunder", "Weissburgunder")),
                NewListing(null, null, emptyList()),
            ),
            aNewWine(4, "VINHAS VELHAS", LUIS_PATO_2019),
            aNewWine(5, "baga natural", LUIS_PATO_2019),
            NewWine(6, WineFacts(), NewListing(null, null, emptyList())),
        )

    private fun refused(
        code: String,
        vararg params: Pair<String, Any?>,
    ) = StoredRefusal("refused", code, mapOf(*params))

    private fun comparable(result: AddWineResult): Any =
        when (result) {
            is AddedWine -> result
            is RefusedWine -> result.index to StoredRefusal.of(result.refusal)
        }

    private companion object {
        const val REFUSED_GRAPE = "Refused while writing"

        val LUIS_PATO_2019 =
            WineFacts(
                producer = Producer.of("Luis Pato"),
                vintage = Vintage.of(2019, Year.of(2026)),
            )

        val NOTES_IN_ENGLISH =
            FieldError(
                "notes.en",
                ErrorCode(ListingCodes.LANGUAGE_UNUSED),
                mapOf("language" to "en"),
            )

        val VINTAGE_INVALID =
            FieldError(
                "vintage",
                ErrorCode(CellarErrors.VINTAGE_INVALID),
                mapOf("min" to 1800, "max" to 2026),
            )
    }
}
