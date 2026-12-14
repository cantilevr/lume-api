package com.lumeserve.api.cellar.internal.core.application.command

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.cellar.events.WineUnpublished
import com.lumeserve.api.cellar.internal.core.domain.WineStatus
import com.lumeserve.api.cellar.testing.CellarFixtures
import com.lumeserve.api.cellar.testing.WineBuilder
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.security.SystemActor
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.Module
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.test.context.event.ApplicationEvents
import org.springframework.test.context.event.RecordApplicationEvents
import java.time.Clock

@RecordApplicationEvents
@Import(AccountFixtures::class, CellarFixtures::class, CommandRows::class)
class UnpublishUnnamedTest(
    dispatcher: Dispatcher,
    private val clock: Clock,
    private val accounts: AccountBuilder,
    private val wines: WineBuilder,
    private val commands: CommandRows,
) : UseCaseTest(dispatcher, clock) {
    @Test
    fun `unpublishes the published wines named only in a removed language, answering how many`() {
        // given
        val account = aSellerInBothLanguages()
        val first = wines.aPublishedWine(account, name = wines.aText(Language.EN to "Old Vines"))
        val second = wines.aPublishedWine(account, name = wines.aText(Language.EN to "Reserve"))
        val id = CommandId.new(clock)

        // when
        val unpublished =
            send(
                UnpublishUnnamed.Command(account, listOf(Language.EN)),
                by = SystemActor,
                commandId = id,
            )

        // then
        unpublished shouldBe 2
        listOf(first, second).forEach { record ->
            val wine = wines.load(account, record.listing.id)
            wine?.status shouldBe WineStatus.DRAFT
            wine?.facts shouldBe record.wine.facts
            wine?.version shouldBe 1
        }
        commands.logged(account, id)?.name shouldBe "cellar:wines:unpublish-unnamed"
    }

    @Test
    fun `leaves drafts, and wines also named in a language the account keeps, as they were`() {
        // given
        val account = aSellerInBothLanguages()
        val draft = wines.aWine(account, name = wines.aText(Language.EN to "Old Vines"))
        val both =
            wines.aPublishedWine(
                account,
                name = wines.aText(Language.PT to "Vinhas Velhas", Language.EN to "Old Vines"),
            )
        val portuguese = wines.aPublishedWine(account)

        // when
        val unpublished =
            send(UnpublishUnnamed.Command(account, listOf(Language.EN)), by = SystemActor)

        // then
        unpublished shouldBe 0
        wines.load(account, draft.listing.id)?.version shouldBe 0
        listOf(both, portuguese).forEach { record ->
            val wine = wines.load(account, record.listing.id)
            wine?.status shouldBe WineStatus.PUBLISHED
            wine?.version shouldBe 0
        }
    }

    @Test
    fun `publishes WineUnpublished for each wine it unpublished`(events: ApplicationEvents) {
        // given
        val account = aSellerInBothLanguages()
        val first = wines.aPublishedWine(account, name = wines.aText(Language.EN to "Old Vines"))
        val second = wines.aPublishedWine(account, name = wines.aText(Language.EN to "Reserve"))
        wines.aPublishedWine(account)

        // when
        send(UnpublishUnnamed.Command(account, listOf(Language.EN)), by = SystemActor)

        // then
        val published = events.stream(WineUnpublished::class.java).toList()
        published.map { it.wine } shouldContainExactlyInAnyOrder
            listOf(first.listing.id, second.listing.id)
        published.forEach { it.header.accountId shouldBe account }
    }

    private fun aSellerInBothLanguages(): AccountId =
        accounts
            .anAccount(
                products = setOf(Module.CELLAR),
                languages = Languages.of(listOf(Language.PT, Language.EN)),
            ).id
}
