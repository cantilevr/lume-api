package com.lumeserve.api.cellar.internal.adapter.event

import com.lumeserve.api.account.events.LanguagesChanged
import com.lumeserve.api.account.internal.core.application.command.ChangeLanguages
import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.cellar.internal.core.application.query.GetWine
import com.lumeserve.api.cellar.internal.core.domain.Wine
import com.lumeserve.api.cellar.internal.core.domain.WineStatus
import com.lumeserve.api.cellar.testing.CellarFixtures
import com.lumeserve.api.cellar.testing.WineBuilder
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.TestPerson
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.event.Listening
import com.lumeserve.api.platform.event.eventually
import com.lumeserve.api.platform.event.isFor
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.EventRows
import com.lumeserve.api.platform.testing.fixtures.LogLines
import com.lumeserve.api.platform.testing.fixtures.text
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.ListingId
import com.lumeserve.api.shared.Module
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.context.annotation.Import
import org.springframework.test.context.event.ApplicationEvents
import org.springframework.test.context.event.RecordApplicationEvents
import java.time.Clock

@Isolated
@RecordApplicationEvents
@ExtendWith(OutputCaptureExtension::class)
@Import(AccountFixtures::class, IdentityFixtures::class, CellarFixtures::class, EventRows::class)
class UnpublishUnnamedListenerTest(
    dispatcher: Dispatcher,
    clock: Clock,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val wines: WineBuilder,
    private val rows: EventRows,
    private val listener: UnpublishUnnamedListener,
) : UseCaseTest(dispatcher, clock) {
    @Test
    fun `removing English takes back to drafts the published wines named only in English`() {
        // given
        val (account, owner) = aSellerIn(Language.PT, Language.EN)
        val english = wines.aPublishedWine(account, name = wines.aText(Language.EN to "Old Vines"))
        val portuguese = wines.aPublishedWine(account)

        // when
        changeLanguages(account, owner, Language.PT)

        // then
        eventually { statusOf(account, english.listing.id) shouldBe WineStatus.DRAFT }
        statusOf(account, portuguese.listing.id) shouldBe WineStatus.PUBLISHED
    }

    @Test
    fun `adding a language or swapping the main one unpublishes nothing`(
        events: ApplicationEvents,
    ) {
        // given
        val (account, owner) = aSellerIn(Language.PT)
        val wine = wines.aPublishedWine(account)

        // when
        changeLanguages(account, owner, Language.PT, Language.EN)
        changeLanguages(account, owner, Language.EN, Language.PT)

        // then
        events.stream(LanguagesChanged::class.java).forEach { delivered(it) }
        val stored = wines.load(account, wine.listing.id)
        stored?.status shouldBe WineStatus.PUBLISHED
        stored?.version shouldBe 0
    }

    @Test
    fun `LanguagesChanged delivered twice unpublishes once`(
        events: ApplicationEvents,
        output: CapturedOutput,
    ) {
        // given
        val (account, owner) = aSellerIn(Language.PT, Language.EN)
        val english = wines.aPublishedWine(account, name = wines.aText(Language.EN to "Old Vines"))
        changeLanguages(account, owner, Language.PT)
        val event = events.stream(LanguagesChanged::class.java).toList().single()
        delivered(event)
        val unpublished = checkNotNull(wines.load(account, english.listing.id))
        checkNotNull(wines.update(account, published(unpublished)))

        // when
        listener.on(event)

        // then
        eventually { deliveriesOf(event, output) shouldBe 2 }
        statusOf(account, english.listing.id) shouldBe WineStatus.PUBLISHED
    }

    @Test
    fun `with Cellar off, the wines stay as they were and the delivery completes`(
        events: ApplicationEvents,
    ) {
        // given
        val account =
            accounts
                .anAccount(languages = Languages.of(listOf(Language.PT, Language.EN)))
                .id
        val owner = people.anOwner(account)
        val english = wines.aPublishedWine(account, name = wines.aText(Language.EN to "Old Vines"))

        // when
        changeLanguages(account, owner, Language.PT)

        // then
        delivered(events.stream(LanguagesChanged::class.java).toList().single())
        val stored = wines.load(account, english.listing.id)
        stored?.status shouldBe WineStatus.PUBLISHED
        stored?.version shouldBe 0
    }

    @Test
    fun `after English is added back, the wine no longer misses its name and stays a draft`() {
        // given
        val (account, owner) = aSellerIn(Language.PT, Language.EN)
        val english = wines.aPublishedWine(account, name = wines.aText(Language.EN to "Old Vines"))
        changeLanguages(account, owner, Language.PT)
        eventually { statusOf(account, english.listing.id) shouldBe WineStatus.DRAFT }
        ask(GetWine.Query(account, english.listing.id), by = owner.actor).missing shouldContain
            "name"

        // when
        changeLanguages(account, owner, Language.PT, Language.EN)

        // then
        val view = ask(GetWine.Query(account, english.listing.id), by = owner.actor)
        view.missing shouldNotContain "name"
        view.status shouldBe WineStatus.DRAFT
    }

    private fun aSellerIn(vararg languages: Language): Pair<AccountId, TestPerson> {
        val account =
            accounts
                .anAccount(
                    products = setOf(Module.CELLAR),
                    languages = Languages.of(languages.toList()),
                ).id
        return account to people.anOwner(account)
    }

    private fun changeLanguages(
        account: AccountId,
        owner: TestPerson,
        vararg languages: Language,
    ) {
        val version = accounts.load(account).version
        send(
            ChangeLanguages.Command(account, version, Languages.of(languages.toList())),
            by = owner.actor,
        )
    }

    private fun delivered(event: LanguagesChanged) =
        eventually {
            rows
                .of(event.header.eventId)
                .filter { it.listener == UnpublishUnnamedListener.NAME }
                .map { it.status } shouldBe listOf("COMPLETED")
        }

    private fun deliveriesOf(
        event: LanguagesChanged,
        output: CapturedOutput,
    ) = LogLines
        .from(output, Listening::class.java.name)
        .count { it.isFor(event.header) && it.text("listener") == UnpublishUnnamedListener.NAME }

    private fun statusOf(
        account: AccountId,
        id: ListingId,
    ) = wines.load(account, id)?.status

    private fun published(wine: Wine) =
        Wine(
            wine.listing,
            wine.account,
            wine.facts,
            wine.sheet,
            WineStatus.PUBLISHED,
            wine.createdAt,
            wine.version,
        )
}
