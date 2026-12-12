package com.lumeserve.api.cellar.internal.core.application.command

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.cellar.events.WineUnpublished
import com.lumeserve.api.cellar.internal.core.domain.WineStatus
import com.lumeserve.api.cellar.testing.CellarFixtures
import com.lumeserve.api.cellar.testing.WineBuilder
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.TestPerson
import com.lumeserve.api.listing.ListingApi
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.files.FileKeys
import com.lumeserve.api.platform.files.FileType
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.testing.fixtures.FakeFileStore
import com.lumeserve.api.platform.testing.fixtures.attempt
import com.lumeserve.api.platform.testing.fixtures.refusalCode
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.ListingId
import com.lumeserve.api.shared.Module
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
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
class UnpublishWineTest(
    dispatcher: Dispatcher,
    private val clock: Clock,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val wines: WineBuilder,
    private val commands: CommandRows,
    private val listings: ListingApi,
    private val files: FakeFileStore,
) : UseCaseTest(dispatcher, clock) {
    @Nested
    inner class `An owner` {
        @Test
        fun `takes a published wine back to a draft, keeping everything, raising its version`() {
            // given
            val (account, owner) = aSeller()
            val record = wines.aPublishedWine(account)
            val id = CommandId.new(clock)

            // when
            val view =
                send(
                    UnpublishWine.Command(account, record.listing.id, 0),
                    by = owner.actor,
                    commandId = id,
                )

            // then
            view.status shouldBe WineStatus.DRAFT
            view.missing.shouldBeEmpty()
            view.version shouldBe 1
            val wine = wines.load(account, record.listing.id)
            wine?.status shouldBe WineStatus.DRAFT
            wine?.facts shouldBe record.wine.facts
            wine?.version shouldBe 1
            listings.get(account, record.listing.id) shouldBe record.listing
            commands.logged(account, id)?.name shouldBe "cellar:wines:unpublish"
        }

        @Test
        fun `answers the sheet's URL`() {
            // given
            val (account, owner) = aSeller()
            val sheet = FileKeys.final(account, Module.CELLAR, FileType.PDF)
            val record = wines.aPublishedWine(account, sheet = sheet)

            // when
            val view =
                send(UnpublishWine.Command(account, record.listing.id, 0), by = owner.actor)

            // then
            view.sheetUrl shouldBe files.publicUrl(sheet).toString()
        }

        @Test
        fun `publishes WineUnpublished with the wine's id`(events: ApplicationEvents) {
            // given
            val (account, owner) = aSeller()
            val record = wines.aPublishedWine(account)

            // when
            unpublish(account, owner, record.listing.id, 0)

            // then
            val published = events.stream(WineUnpublished::class.java).toList()
            published.map { it.wine } shouldContainExactly listOf(record.listing.id)
            published.single().header.accountId shouldBe account
        }

        @Test
        fun `unpublishing a draft writes nothing and publishes nothing`(events: ApplicationEvents) {
            // given
            val (account, owner) = aSeller()
            val record = wines.aWine(account)

            // when
            val view = unpublish(account, owner, record.listing.id, 0)

            // then
            view.status shouldBe WineStatus.DRAFT
            view.version shouldBe 0
            wines.load(account, record.listing.id)?.version shouldBe 0
            events.stream(WineUnpublished::class.java).toList().shouldBeEmpty()
        }

        @Test
        fun `unpublishing twice writes once`(events: ApplicationEvents) {
            // given
            val (account, owner) = aSeller()
            val record = wines.aPublishedWine(account)
            unpublish(account, owner, record.listing.id, 0)

            // when
            val view = unpublish(account, owner, record.listing.id, 1)

            // then
            view.version shouldBe 1
            wines.load(account, record.listing.id)?.version shouldBe 1
            events.stream(WineUnpublished::class.java).toList() shouldHaveSize 1
        }

        @Test
        fun `answers a retry with the same id as the unpublish it already did`(
            events: ApplicationEvents,
        ) {
            // given
            val (account, owner) = aSeller()
            val record = wines.aPublishedWine(account)
            val id = CommandId.new(clock)
            val command = UnpublishWine.Command(account, record.listing.id, 0)
            val first = send(command, by = owner.actor, commandId = id)

            // when
            val retry = send(command, by = owner.actor, commandId = id)

            // then
            retry shouldBe first
            events.stream(WineUnpublished::class.java).toList() shouldHaveSize 1
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `a version that isn't the wine's, as stale, unpublishing nothing`(
            events: ApplicationEvents,
        ) {
            // given
            val (account, owner) = aSeller()
            val record = wines.aPublishedWine(account)

            // when
            val result = attempt { unpublish(account, owner, record.listing.id, 3) }

            // then
            refusalCode(result) shouldBe "conflict.stale"
            wines.load(account, record.listing.id)?.status shouldBe WineStatus.PUBLISHED
            events.stream(WineUnpublished::class.java).toList().shouldBeEmpty()
        }

        @Test
        fun `a draft at a version that isn't its own, as stale`() {
            // given
            val (account, owner) = aSeller()
            val record = wines.aWine(account)

            // when
            val result = attempt { unpublish(account, owner, record.listing.id, 3) }

            // then
            refusalCode(result) shouldBe "conflict.stale"
        }

        @Test
        fun `a wine the account doesn't have, as not found`() {
            // given
            val (account, owner) = aSeller()
            val (other, _) = aSeller()
            val theirs = wines.aPublishedWine(other)

            // when
            val unknown = attempt { unpublish(account, owner, ListingId(UUID.randomUUID()), 0) }
            val another = attempt { unpublish(account, owner, theirs.listing.id, 0) }

            // then
            refusalCode(unknown) shouldBe "cellar.wine.not_found"
            refusalCode(another) shouldBe "cellar.wine.not_found"
            wines.load(other, theirs.listing.id)?.status shouldBe WineStatus.PUBLISHED
        }

        @Test
        fun `with Cellar off, as product off`() {
            // given
            val account = accounts.anAccount().id
            val owner = people.anOwner(account)

            // when
            val result = attempt { unpublish(account, owner, ListingId(UUID.randomUUID()), 0) }

            // then
            refusalCode(result) shouldBe "product.off"
        }

        @Test
        fun `without cellar wines unpublish, as access denied`() {
            // given
            val (account, _) = aSeller()
            val record = wines.aPublishedWine(account)

            // when
            val result = attempt { unpublish(account, people.aPerson(), record.listing.id, 0) }

            // then
            refusalCode(result) shouldBe "access.denied"
            wines.load(account, record.listing.id)?.status shouldBe WineStatus.PUBLISHED
        }
    }

    private fun aSeller(): Pair<AccountId, TestPerson> {
        val account = accounts.anAccount(products = setOf(Module.CELLAR)).id
        return account to people.anOwner(account)
    }

    private fun unpublish(
        account: AccountId,
        by: TestPerson,
        wine: ListingId,
        version: Long,
    ) = send(UnpublishWine.Command(account, wine, version), by = by.actor)
}
