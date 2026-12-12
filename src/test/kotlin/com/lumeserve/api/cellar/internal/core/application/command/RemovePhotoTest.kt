package com.lumeserve.api.cellar.internal.core.application.command

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.cellar.events.WineChanged
import com.lumeserve.api.cellar.internal.core.application.query.GetWine
import com.lumeserve.api.cellar.internal.core.domain.WineStatus
import com.lumeserve.api.cellar.testing.CellarFixtures
import com.lumeserve.api.cellar.testing.WineBuilder
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.TestPerson
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.files.FileBytes
import com.lumeserve.api.platform.files.FileKey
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
class RemovePhotoTest(
    dispatcher: Dispatcher,
    private val clock: Clock,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val wines: WineBuilder,
    private val files: FakeFileStore,
    private val commands: CommandRows,
) : UseCaseTest(dispatcher, clock) {
    @Nested
    inner class `An owner` {
        @Test
        fun `removes the photo, raising the version, leaving the file for the sweep, logged`() {
            // given
            val (account, owner) = aSeller()
            val (wine, photo) = aWineWithAPhoto(account)
            val id = CommandId.new(clock)

            // when
            val view =
                send(RemovePhoto.Command(account, wine, 0), by = owner.actor, commandId = id)

            // then
            view.photoUrl.shouldBeNull()
            view.version shouldBe 1
            wines.load(account, wine)?.version shouldBe 1
            ask(GetWine.Query(account, wine), by = owner.actor).photoUrl.shouldBeNull()
            files.files.containsKey(photo) shouldBe true
            commands.logged(account, id)?.name shouldBe "cellar:photos:remove"
        }

        @Test
        fun `removes a published wine's photo, keeping it published`() {
            // given
            val (account, owner) = aSeller()
            val wine = wines.aPublishedWine(account).wine.listing
            send(ChangePhoto.Command(account, wine, 0, uploaded(account)), by = owner.actor)

            // when
            val view = send(RemovePhoto.Command(account, wine, 1), by = owner.actor)

            // then
            view.status shouldBe WineStatus.PUBLISHED
            view.photoUrl.shouldBeNull()
        }

        @Test
        fun `keeps the sheet, answering its URL`() {
            // given
            val (account, owner) = aSeller()
            val sheet = FileKeys.final(account, Module.CELLAR, FileType.PDF)
            val wine = wines.aWine(account, sheet = sheet).wine.listing

            // when
            val view = send(RemovePhoto.Command(account, wine, 0), by = owner.actor)

            // then
            view.sheetUrl shouldBe files.publicUrl(sheet).toString()
        }

        @Test
        fun `publishes WineChanged with the wine's id`(events: ApplicationEvents) {
            // given
            val (account, owner) = aSeller()
            val (wine, _) = aWineWithAPhoto(account)

            // when
            send(RemovePhoto.Command(account, wine, 0), by = owner.actor)

            // then
            val changed = events.stream(WineChanged::class.java).toList()
            changed.map { it.wine } shouldContainExactly listOf(wine)
            changed.single().header.accountId shouldBe account
        }

        @Test
        fun `removing a photo the wine doesn't have writes nothing and publishes nothing`(
            events: ApplicationEvents,
        ) {
            // given
            val (account, owner) = aSeller()
            val wine = wines.aWine(account).wine.listing

            // when
            val view = send(RemovePhoto.Command(account, wine, 0), by = owner.actor)

            // then
            view.version shouldBe 0
            view.photoUrl.shouldBeNull()
            wines.load(account, wine)?.version shouldBe 0
            events.stream(WineChanged::class.java).toList().shouldBeEmpty()
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `a version that isn't the wine's, as stale, keeping the photo`(
            events: ApplicationEvents,
        ) {
            // given
            val (account, owner) = aSeller()
            val (wine, _) = aWineWithAPhoto(account)

            // when
            val result = attempt { send(RemovePhoto.Command(account, wine, 3), by = owner.actor) }

            // then
            refusalCode(result) shouldBe "conflict.stale"
            ask(GetWine.Query(account, wine), by = owner.actor).photoUrl.shouldNotBeNull()
            events.stream(WineChanged::class.java).toList().shouldBeEmpty()
        }

        @Test
        fun `a version that isn't the wine's, as stale, even with no photo to remove`() {
            // given
            val (account, owner) = aSeller()
            val wine = wines.aWine(account).wine.listing

            // when
            val result = attempt { send(RemovePhoto.Command(account, wine, 3), by = owner.actor) }

            // then
            refusalCode(result) shouldBe "conflict.stale"
        }

        @Test
        fun `a wine the account doesn't have, as not found`() {
            // given
            val (account, owner) = aSeller()
            val (other, _) = aSeller()
            val (theirs, _) = aWineWithAPhoto(other)

            // when
            val unknown =
                attempt {
                    send(
                        RemovePhoto.Command(account, ListingId(UUID.randomUUID()), 0),
                        by = owner.actor,
                    )
                }
            val another =
                attempt { send(RemovePhoto.Command(account, theirs, 0), by = owner.actor) }

            // then
            refusalCode(unknown) shouldBe "cellar.wine.not_found"
            refusalCode(another) shouldBe "cellar.wine.not_found"
            wines.load(other, theirs)?.version shouldBe 0
        }

        @Test
        fun `with Cellar off, as product off`() {
            // given
            val account = accounts.anAccount().id
            val owner = people.anOwner(account)

            // when
            val result =
                attempt {
                    send(
                        RemovePhoto.Command(account, ListingId(UUID.randomUUID()), 0),
                        by = owner.actor,
                    )
                }

            // then
            refusalCode(result) shouldBe "product.off"
        }

        @Test
        fun `without cellar photos remove, as access denied`() {
            // given
            val (account, _) = aSeller()
            val (wine, _) = aWineWithAPhoto(account)

            // when
            val result =
                attempt { send(RemovePhoto.Command(account, wine, 0), by = people.aPerson().actor) }

            // then
            refusalCode(result) shouldBe "access.denied"
        }
    }

    private fun aSeller(): Pair<AccountId, TestPerson> {
        val account = accounts.anAccount(products = setOf(Module.CELLAR)).id
        return account to people.anOwner(account)
    }

    private fun aWineWithAPhoto(account: AccountId): Pair<ListingId, FileKey> {
        val photo = FileKeys.final(account, Module.LISTING, FileType.PNG)
        files.put(photo, FileBytes.PNG)
        return wines.aWine(account, photo = photo).wine.listing to photo
    }

    private fun uploaded(account: AccountId): FileKey =
        FileKeys.pending(account).also { files.put(it, FileBytes.PNG) }
}
