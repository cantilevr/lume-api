package com.lumeserve.api.cellar.internal.core.application.command

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.cellar.events.WineRemoved
import com.lumeserve.api.cellar.internal.core.application.port.WineQuery
import com.lumeserve.api.cellar.internal.core.application.query.GetWine
import com.lumeserve.api.cellar.internal.core.application.query.ListWines
import com.lumeserve.api.cellar.internal.core.domain.Producer
import com.lumeserve.api.cellar.internal.core.domain.WineFacts
import com.lumeserve.api.cellar.testing.CellarFixtures
import com.lumeserve.api.cellar.testing.WineBuilder
import com.lumeserve.api.cellar.testing.WineRows
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.TestPerson
import com.lumeserve.api.listing.ListingApi
import com.lumeserve.api.listing.ListingInput
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.testing.fixtures.attempt
import com.lumeserve.api.platform.testing.fixtures.refusalCode
import com.lumeserve.api.platform.web.PageRequest
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language.PT
import com.lumeserve.api.shared.ListingId
import com.lumeserve.api.shared.Module
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.test.context.event.ApplicationEvents
import org.springframework.test.context.event.RecordApplicationEvents
import java.time.Clock
import java.util.UUID

@RecordApplicationEvents
@Import(AccountFixtures::class, IdentityFixtures::class, CellarFixtures::class, CommandRows::class)
class RemoveWineTest(
    dispatcher: Dispatcher,
    private val clock: Clock,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val wines: WineBuilder,
    private val rows: WineRows,
    private val commands: CommandRows,
    private val listings: ListingApi,
) : UseCaseTest(dispatcher, clock) {
    @Nested
    inner class `An owner` {
        @Test
        fun `removes a wine with its grapes and its listing, gone from the list and from get`() {
            // given
            val (account, owner) = aSeller()
            val record =
                wines.aWine(
                    account,
                    WineFacts(producer = Producer.of("Luis Pato"), grapes = wines.grapes("Baga")),
                    name = wines.aText(PT to "Vinhas Velhas"),
                    notes = wines.aText(PT to "Fruta preta"),
                    offers = listOf(wines.anOffer()),
                )
            val kept = wines.aWine(account)
            val id = CommandId.new(clock)

            // when
            send(
                RemoveWine.Command(account, record.listing.id, 0),
                by = owner.actor,
                commandId = id,
            )

            // then
            wines.load(account, record.listing.id).shouldBeNull()
            rows.grapesIn(account, record.listing.id).shouldBeEmpty()
            refusalCode(attempt { listings.get(account, record.listing.id) }) shouldBe
                "listing.not_found"
            list(account, owner).map { it.id } shouldContainExactly listOf(kept.listing.id)
            refusalCode(attempt { get(account, owner, record.listing.id) }) shouldBe
                "cellar.wine.not_found"
            commands.logged(account, id)?.name shouldBe "cellar:wines:remove"
        }

        @Test
        fun `removes a published wine`() {
            // given
            val (account, owner) = aSeller()
            val record = wines.aPublishedWine(account)

            // when
            remove(account, owner, record.listing.id, 0)

            // then
            wines.load(account, record.listing.id).shouldBeNull()
        }

        @Test
        fun `removes a wine at the version it moved on to`() {
            // given
            val (account, owner) = aSeller()
            val record = wines.aWine(account)
            send(
                ChangeWine.Command(
                    account,
                    record.listing.id,
                    0,
                    WineFacts(producer = Producer.of("Luis Pato")),
                    ListingInput(null, null, emptyList()),
                ),
                by = owner.actor,
            )

            // when
            remove(account, owner, record.listing.id, 1)

            // then
            wines.load(account, record.listing.id).shouldBeNull()
        }

        @Test
        fun `publishes WineRemoved with the wine's id`(events: ApplicationEvents) {
            // given
            val (account, owner) = aSeller()
            val record = wines.aWine(account)

            // when
            remove(account, owner, record.listing.id, 0)

            // then
            val published = events.stream(WineRemoved::class.java).toList()
            published.map { it.wine } shouldContainExactly listOf(record.listing.id)
            published.single().header.accountId shouldBe account
        }

        @Test
        fun `answers a retry with the same id as the remove it already did`(
            events: ApplicationEvents,
        ) {
            // given
            val (account, owner) = aSeller()
            val record = wines.aWine(account)
            val id = CommandId.new(clock)
            val command = RemoveWine.Command(account, record.listing.id, 0)
            send(command, by = owner.actor, commandId = id)

            // when
            send(command, by = owner.actor, commandId = id)

            // then
            wines.load(account, record.listing.id).shouldBeNull()
            events.stream(WineRemoved::class.java).toList() shouldHaveSize 1
        }

        @Test
        fun `keeps the wine when its listing can't be removed, as one transaction`(
            events: ApplicationEvents,
        ) {
            // given
            val (account, owner) = aSeller()
            val record = wines.aWine(account, WineFacts(grapes = wines.grapes("Baga")))
            wines.removeListing(account, record.listing.id)

            // when
            val result = attempt { remove(account, owner, record.listing.id, 0) }

            // then
            refusalCode(result) shouldBe "listing.not_found"
            wines.load(account, record.listing.id).shouldNotBeNull()
            rows.grapesIn(account, record.listing.id) shouldContainExactly listOf(0 to "Baga")
            events.stream(WineRemoved::class.java).toList().shouldBeEmpty()
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `a version that isn't the wine's, as stale, removing nothing`(
            events: ApplicationEvents,
        ) {
            // given
            val (account, owner) = aSeller()
            val record = wines.aWine(account, name = wines.aText(PT to "Vinhas Velhas"))

            // when
            val result = attempt { remove(account, owner, record.listing.id, 3) }

            // then
            refusalCode(result) shouldBe "conflict.stale"
            wines.load(account, record.listing.id).shouldNotBeNull()
            listings.get(account, record.listing.id) shouldBe record.listing
            events.stream(WineRemoved::class.java).toList().shouldBeEmpty()
        }

        @Test
        fun `a wine the account doesn't have, as not found`() {
            // given
            val (account, owner) = aSeller()
            val (other, _) = aSeller()
            val theirs = wines.aWine(other)

            // when
            val unknown = attempt { remove(account, owner, ListingId(UUID.randomUUID()), 0) }
            val another = attempt { remove(account, owner, theirs.listing.id, 0) }

            // then
            refusalCode(unknown) shouldBe "cellar.wine.not_found"
            refusalCode(another) shouldBe "cellar.wine.not_found"
            wines.load(other, theirs.listing.id).shouldNotBeNull()
        }

        @Test
        fun `a wine already removed, as not found`() {
            // given
            val (account, owner) = aSeller()
            val record = wines.aWine(account)
            remove(account, owner, record.listing.id, 0)

            // when
            val result = attempt { remove(account, owner, record.listing.id, 0) }

            // then
            refusalCode(result) shouldBe "cellar.wine.not_found"
        }

        @Test
        fun `with Cellar off, as product off`() {
            // given
            val account = accounts.anAccount().id
            val owner = people.anOwner(account)

            // when
            val result = attempt { remove(account, owner, ListingId(UUID.randomUUID()), 0) }

            // then
            refusalCode(result) shouldBe "product.off"
        }

        @Test
        fun `without cellar wines remove, as access denied`() {
            // given
            val (account, _) = aSeller()
            val record = wines.aWine(account)

            // when
            val result = attempt { remove(account, people.aPerson(), record.listing.id, 0) }

            // then
            refusalCode(result) shouldBe "access.denied"
            wines.load(account, record.listing.id).shouldNotBeNull()
        }
    }

    private fun aSeller(): Pair<AccountId, TestPerson> {
        val account = accounts.anAccount(products = setOf(Module.CELLAR)).id
        return account to people.anOwner(account)
    }

    private fun remove(
        account: AccountId,
        by: TestPerson,
        wine: ListingId,
        version: Long,
    ) = send(RemoveWine.Command(account, wine, version), by = by.actor)

    private fun list(
        account: AccountId,
        by: TestPerson,
    ) = ask(
        ListWines.Query(account, PageRequest(null, limit = 50, count = false), WineQuery()),
        by = by.actor,
    ).items

    private fun get(
        account: AccountId,
        by: TestPerson,
        wine: ListingId,
    ) = ask(GetWine.Query(account, wine), by = by.actor)
}
