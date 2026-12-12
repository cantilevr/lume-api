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
import com.lumeserve.api.platform.error.Invalid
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
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldMatch
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.test.context.event.ApplicationEvents
import org.springframework.test.context.event.RecordApplicationEvents
import java.time.Clock
import java.util.UUID

@RecordApplicationEvents
@Import(AccountFixtures::class, IdentityFixtures::class, CellarFixtures::class, CommandRows::class)
class ChangeSheetTest(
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
        fun `sets the sheet, copied under cellar's prefix, raising the version, logged`() {
            // given
            val (account, owner) = aSeller()
            val wine = wines.aWine(account).wine.listing
            val pending = uploaded(account, FileBytes.PDF)
            val id = CommandId.new(clock)

            // when
            val view =
                send(
                    ChangeSheet.Command(account, wine, 0, pending),
                    by = owner.actor,
                    commandId = id,
                )

            // then
            val key = copied(account)
            val url = files.publicUrl(key).toString()
            view.sheetUrl shouldBe url
            key.value shouldMatch Regex("^accounts/${account.value}/cellar/[0-9a-f-]{36}\\.pdf$")
            files.typeOf(key) shouldBe FileType.PDF
            view.version shouldBe 1
            wines.load(account, wine)?.version shouldBe 1
            get(account, owner, wine).sheetUrl shouldBe url
            commands.logged(account, id)?.name shouldBe "cellar:sheets:change"
        }

        @Test
        fun `replaces a sheet, leaving the old file for cellar's sweep`() {
            // given
            val (account, owner) = aSeller()
            val old = FileKeys.final(account, Module.CELLAR, FileType.PDF)
            files.put(old, FileBytes.PDF)
            val wine = wines.aWine(account, sheet = old).wine.listing

            // when
            val view =
                send(
                    ChangeSheet.Command(account, wine, 0, uploaded(account, FileBytes.PDF)),
                    by = owner.actor,
                )

            // then
            val key = copied(account, except = old)
            view.sheetUrl shouldBe files.publicUrl(key).toString()
            files.typeOf(key) shouldBe FileType.PDF
            files.files.containsKey(old) shouldBe true
        }

        @Test
        fun `keeps the photo`() {
            // given
            val (account, owner) = aSeller()
            val photo = FileKeys.final(account, Module.LISTING, FileType.PNG)
            val wine = wines.aWine(account, photo = photo).wine.listing

            // when
            val view =
                send(
                    ChangeSheet.Command(account, wine, 0, uploaded(account, FileBytes.PDF)),
                    by = owner.actor,
                )

            // then
            view.photoUrl shouldBe files.publicUrl(photo).toString()
        }

        @Test
        fun `changes a published wine's sheet, keeping it published`() {
            // given
            val (account, owner) = aSeller()
            val wine = wines.aPublishedWine(account).wine.listing

            // when
            val view =
                send(
                    ChangeSheet.Command(account, wine, 0, uploaded(account, FileBytes.PDF)),
                    by = owner.actor,
                )

            // then
            view.status shouldBe WineStatus.PUBLISHED
            view.sheetUrl.shouldNotBeNull()
        }

        @Test
        fun `publishes WineChanged with the wine's id`(events: ApplicationEvents) {
            // given
            val (account, owner) = aSeller()
            val wine = wines.aWine(account).wine.listing

            // when
            send(
                ChangeSheet.Command(account, wine, 0, uploaded(account, FileBytes.PDF)),
                by = owner.actor,
            )

            // then
            val changed = events.stream(WineChanged::class.java).toList()
            changed.map { it.wine } shouldContainExactly listOf(wine)
            changed.single().header.accountId shouldBe account
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `nothing at the key, as not uploaded`() {
            // given
            val (account, owner) = aSeller()

            // when / then
            refusedOnKey(account, owner, FileKeys.pending(account), "cellar.sheet.not_uploaded")
        }

        @Test
        fun `a file that isn't really a PDF, as the wrong type`() {
            // given
            val (account, owner) = aSeller()

            // when / then
            refusedOnKey(
                account,
                owner,
                uploaded(account, FileBytes.PNG),
                "cellar.sheet.wrong_type",
            )
        }

        @Test
        fun `a file over 10 MB, as too large`() {
            // given
            val (account, owner) = aSeller()
            val large = FileBytes.PDF + ByteArray(10 * 1024 * 1024)

            // when / then
            refusedOnKey(account, owner, uploaded(account, large), "cellar.sheet.too_large")
        }

        @Test
        fun `a version that isn't the wine's, as stale, keeping the sheet`(
            events: ApplicationEvents,
        ) {
            // given
            val (account, owner) = aSeller()
            val wine = wines.aWine(account).wine.listing

            // when
            val result =
                attempt {
                    send(
                        ChangeSheet.Command(account, wine, 3, uploaded(account, FileBytes.PDF)),
                        by = owner.actor,
                    )
                }

            // then
            refusalCode(result) shouldBe "conflict.stale"
            get(account, owner, wine).sheetUrl.shouldBeNull()
            events.stream(WineChanged::class.java).toList().shouldBeEmpty()
        }

        @Test
        fun `a wine the account doesn't have, as not found`() {
            // given
            val (account, owner) = aSeller()
            val (other, _) = aSeller()
            val theirs = wines.aWine(other).wine.listing

            // when
            val unknown =
                attempt {
                    send(
                        ChangeSheet.Command(
                            account,
                            ListingId(UUID.randomUUID()),
                            0,
                            uploaded(account, FileBytes.PDF),
                        ),
                        by = owner.actor,
                    )
                }
            val another =
                attempt {
                    send(
                        ChangeSheet.Command(account, theirs, 0, uploaded(account, FileBytes.PDF)),
                        by = owner.actor,
                    )
                }

            // then
            refusalCode(unknown) shouldBe "cellar.wine.not_found"
            refusalCode(another) shouldBe "cellar.wine.not_found"
            wines.load(other, theirs)?.version shouldBe 0
        }

        @Test
        fun `R2 not answering, as unavailable, writing nothing and releasing the claim`() {
            // given
            val (account, owner) = aSeller()
            val wine = wines.aWine(account).wine.listing
            val pending = uploaded(account, FileBytes.PDF)
            val id = CommandId.new(clock)
            files.unavailableAt(pending)

            // when
            val result =
                attempt {
                    send(
                        ChangeSheet.Command(account, wine, 0, pending),
                        by = owner.actor,
                        commandId = id,
                    )
                }

            // then
            refusalCode(result) shouldBe "server.unavailable"
            wines.load(account, wine)?.version shouldBe 0
            commands.logged(account, id).shouldBeNull()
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
                        ChangeSheet.Command(
                            account,
                            ListingId(UUID.randomUUID()),
                            0,
                            uploaded(account, FileBytes.PDF),
                        ),
                        by = owner.actor,
                    )
                }

            // then
            refusalCode(result) shouldBe "product.off"
        }

        @Test
        fun `without cellar sheets change, as access denied`() {
            // given
            val (account, _) = aSeller()
            val wine = wines.aWine(account).wine.listing

            // when
            val result =
                attempt {
                    send(
                        ChangeSheet.Command(account, wine, 0, uploaded(account, FileBytes.PDF)),
                        by = people.aPerson().actor,
                    )
                }

            // then
            refusalCode(result) shouldBe "access.denied"
        }

        private fun refusedOnKey(
            account: AccountId,
            owner: TestPerson,
            key: FileKey,
            code: String,
        ) {
            // given
            val wine = wines.aWine(account).wine.listing

            // when
            val refusal =
                shouldThrow<Invalid> {
                    send(ChangeSheet.Command(account, wine, 0, key), by = owner.actor)
                }

            // then
            refusal.errors.single().field shouldBe "key"
            refusal.errors
                .single()
                .code.key shouldBe code
            wines.load(account, wine)?.version shouldBe 0
        }
    }

    private fun aSeller(): Pair<AccountId, TestPerson> {
        val account = accounts.anAccount(products = setOf(Module.CELLAR)).id
        return account to people.anOwner(account)
    }

    private fun uploaded(
        account: AccountId,
        bytes: ByteArray,
    ): FileKey = FileKeys.pending(account).also { files.put(it, bytes) }

    private fun copied(
        account: AccountId,
        except: FileKey? = null,
    ): FileKey =
        files
            .list(FileKeys.prefix(account, Module.CELLAR))
            .map { it.key }
            .single { it != except }

    private fun get(
        account: AccountId,
        by: TestPerson,
        wine: ListingId,
    ) = ask(GetWine.Query(account, wine), by = by.actor)
}
