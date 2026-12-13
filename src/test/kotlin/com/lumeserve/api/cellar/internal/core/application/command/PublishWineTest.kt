package com.lumeserve.api.cellar.internal.core.application.command

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.account.testing.AccountRows
import com.lumeserve.api.cellar.events.WinePublished
import com.lumeserve.api.cellar.internal.core.application.service.WineRecord
import com.lumeserve.api.cellar.internal.core.domain.Alcohol
import com.lumeserve.api.cellar.internal.core.domain.Producer
import com.lumeserve.api.cellar.internal.core.domain.WineFacts
import com.lumeserve.api.cellar.internal.core.domain.WineStatus
import com.lumeserve.api.cellar.testing.CellarFixtures
import com.lumeserve.api.cellar.testing.WineBuilder
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.TestPerson
import com.lumeserve.api.listing.TranslatedText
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
import com.lumeserve.api.shared.Language.EN
import com.lumeserve.api.shared.Language.PT
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.ListingId
import com.lumeserve.api.shared.Module
import io.kotest.assertions.throwables.shouldThrow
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
import com.lumeserve.api.platform.error.Refused as PlatformRefused

@RecordApplicationEvents
@Import(AccountFixtures::class, IdentityFixtures::class, CellarFixtures::class, CommandRows::class)
class PublishWineTest(
    dispatcher: Dispatcher,
    private val clock: Clock,
    private val accounts: AccountBuilder,
    private val accountRows: AccountRows,
    private val people: PersonBuilder,
    private val wines: WineBuilder,
    private val commands: CommandRows,
    private val files: FakeFileStore,
) : UseCaseTest(dispatcher, clock) {
    @Nested
    inner class `An owner` {
        @Test
        fun `publishes a complete draft, raising its version, answering it published`() {
            // given
            val (account, owner) = aSeller()
            val record = aCompleteDraft(account)
            val id = CommandId.new(clock)

            // when
            val view =
                send(
                    PublishWine.Command(account, record.listing.id, 0),
                    by = owner.actor,
                    commandId = id,
                )

            // then
            view.status shouldBe WineStatus.PUBLISHED
            view.missing.shouldBeEmpty()
            view.version shouldBe 1
            val wine = wines.load(account, record.listing.id)
            wine?.status shouldBe WineStatus.PUBLISHED
            wine?.version shouldBe 1
            commands.logged(account, id)?.name shouldBe "cellar:wines:publish"
        }

        @Test
        fun `answers the sheet's URL`() {
            // given
            val (account, owner) = aSeller()
            val sheet = FileKeys.final(account, Module.CELLAR, FileType.PDF)
            val draft = aCompleteDraft(account)
            wines.update(account, draft.wine.apply { changeSheet(sheet) })

            // when
            val view = publish(account, owner, draft.listing.id, 1)

            // then
            view.sheetUrl shouldBe files.publicUrl(sheet).toString()
        }

        @Test
        fun `publishes a wine with no region, grapes or vintage`() {
            // given
            val (account, owner) = aSeller()
            val record =
                aCompleteDraft(
                    account,
                    WineFacts(producer = Producer.of("Luis Pato"), alcohol = Alcohol.of(135)),
                )

            // when
            val view = publish(account, owner, record.listing.id, 0)

            // then
            view.status shouldBe WineStatus.PUBLISHED
        }

        @Test
        fun `publishes WinePublished with the wine's id`(events: ApplicationEvents) {
            // given
            val (account, owner) = aSeller()
            val record = aCompleteDraft(account)

            // when
            publish(account, owner, record.listing.id, 0)

            // then
            val published = events.stream(WinePublished::class.java).toList()
            published.map { it.wine } shouldContainExactly listOf(record.listing.id)
            published.single().header.accountId shouldBe account
        }

        @Test
        fun `publishing a published wine writes nothing and publishes nothing`(
            events: ApplicationEvents,
        ) {
            // given
            val (account, owner) = aSeller()
            val record = wines.aPublishedWine(account)

            // when
            val view = publish(account, owner, record.listing.id, 0)

            // then
            view.status shouldBe WineStatus.PUBLISHED
            view.version shouldBe 0
            wines.load(account, record.listing.id)?.version shouldBe 0
            events.stream(WinePublished::class.java).toList().shouldBeEmpty()
        }

        @Test
        fun `publishing twice writes once`(events: ApplicationEvents) {
            // given
            val (account, owner) = aSeller()
            val record = aCompleteDraft(account)
            publish(account, owner, record.listing.id, 0)

            // when
            val view = publish(account, owner, record.listing.id, 1)

            // then
            view.version shouldBe 1
            wines.load(account, record.listing.id)?.version shouldBe 1
            events.stream(WinePublished::class.java).toList() shouldHaveSize 1
        }

        @Test
        fun `answers a retry with the same id as the publish it already did`(
            events: ApplicationEvents,
        ) {
            // given
            val (account, owner) = aSeller()
            val record = aCompleteDraft(account)
            val id = CommandId.new(clock)
            val command = PublishWine.Command(account, record.listing.id, 0)
            val first = send(command, by = owner.actor, commandId = id)

            // when
            val retry = send(command, by = owner.actor, commandId = id)

            // then
            retry shouldBe first
            events.stream(WinePublished::class.java).toList() shouldHaveSize 1
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `an empty draft, as incomplete, with everything missing in order, saving nothing`(
            events: ApplicationEvents,
        ) {
            // given
            val (account, owner) = aSeller()
            val record = wines.aWine(account)

            // when
            val refused =
                shouldThrow<PlatformRefused> {
                    publish(account, owner, record.listing.id, 0)
                }

            // then
            refused.code.key shouldBe "cellar.wine.incomplete"
            refused.params shouldBe
                mapOf("missing" to listOf("producer", "alcohol", "name", "offers"))
            val wine = wines.load(account, record.listing.id)
            wine?.status shouldBe WineStatus.DRAFT
            wine?.version shouldBe 0
            events.stream(WinePublished::class.java).toList().shouldBeEmpty()
        }

        @Test
        fun `a name only in a language the account doesn't have, as incomplete with the name`() {
            // given
            val (account, owner) = aSeller(Languages.of(listOf(PT, EN)))
            val record = aCompleteDraft(account, name = wines.aText(EN to "Old Vines"))
            accountRows.rewriteLanguagesIn(account, listOf("pt" to 1))

            // when
            val refused =
                shouldThrow<PlatformRefused> {
                    publish(account, owner, record.listing.id, 0)
                }

            // then
            refused.code.key shouldBe "cellar.wine.incomplete"
            refused.params shouldBe mapOf("missing" to listOf("name"))
        }

        @Test
        fun `a version that isn't the wine's, as stale, publishing nothing`(
            events: ApplicationEvents,
        ) {
            // given
            val (account, owner) = aSeller()
            val record = aCompleteDraft(account)

            // when
            val result = attempt { publish(account, owner, record.listing.id, 3) }

            // then
            refusalCode(result) shouldBe "conflict.stale"
            wines.load(account, record.listing.id)?.status shouldBe WineStatus.DRAFT
            events.stream(WinePublished::class.java).toList().shouldBeEmpty()
        }

        @Test
        fun `a published wine at a version that isn't its own, as stale`() {
            // given
            val (account, owner) = aSeller()
            val record = wines.aPublishedWine(account)

            // when
            val result = attempt { publish(account, owner, record.listing.id, 3) }

            // then
            refusalCode(result) shouldBe "conflict.stale"
        }

        @Test
        fun `a wine the account doesn't have, as not found`() {
            // given
            val (account, owner) = aSeller()
            val (other, _) = aSeller()
            val theirs = aCompleteDraft(other)

            // when
            val unknown = attempt { publish(account, owner, ListingId(UUID.randomUUID()), 0) }
            val another = attempt { publish(account, owner, theirs.listing.id, 0) }

            // then
            refusalCode(unknown) shouldBe "cellar.wine.not_found"
            refusalCode(another) shouldBe "cellar.wine.not_found"
            wines.load(other, theirs.listing.id)?.status shouldBe WineStatus.DRAFT
        }

        @Test
        fun `with Cellar off, as product off`() {
            // given
            val account = accounts.anAccount().id
            val owner = people.anOwner(account)

            // when
            val result = attempt { publish(account, owner, ListingId(UUID.randomUUID()), 0) }

            // then
            refusalCode(result) shouldBe "product.off"
        }

        @Test
        fun `without cellar wines publish, as access denied`() {
            // given
            val (account, _) = aSeller()
            val record = aCompleteDraft(account)

            // when
            val result = attempt { publish(account, people.aPerson(), record.listing.id, 0) }

            // then
            refusalCode(result) shouldBe "access.denied"
            wines.load(account, record.listing.id)?.status shouldBe WineStatus.DRAFT
        }
    }

    private fun aSeller(languages: Languages = Languages.DEFAULT): Pair<AccountId, TestPerson> {
        val account = accounts.anAccount(products = setOf(Module.CELLAR), languages = languages).id
        return account to people.anOwner(account)
    }

    private fun aCompleteDraft(
        account: AccountId,
        facts: WineFacts =
            WineFacts(
                producer = Producer.of("Luis Pato"),
                grapes = wines.grapes("Baga"),
                alcohol = Alcohol.of(135),
            ),
        name: TranslatedText = wines.aText(PT to "Vinhas Velhas"),
    ): WineRecord = wines.aWine(account, facts, name = name, offers = listOf(wines.anOffer()))

    private fun publish(
        account: AccountId,
        by: TestPerson,
        wine: ListingId,
        version: Long,
    ) = send(PublishWine.Command(account, wine, version), by = by.actor)
}
