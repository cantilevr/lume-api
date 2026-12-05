package com.lumeserve.api.account.internal.core.application.command

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.Conflict
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.error.NotAllowed
import com.lumeserve.api.platform.error.Unavailable
import com.lumeserve.api.platform.files.FileBytes
import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.platform.files.FileKeys
import com.lumeserve.api.platform.files.FileType
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.testing.fixtures.FakeFileStore
import com.lumeserve.api.shared.AccountId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldMatch
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import java.time.Clock
import java.util.UUID

@Import(AccountFixtures::class, IdentityFixtures::class, CommandRows::class)
class ChangeLogoTest(
    dispatcher: Dispatcher,
    private val clock: Clock,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val files: FakeFileStore,
    private val commands: CommandRows,
) : UseCaseTest(dispatcher, clock) {
    @Nested
    inner class `An owner` {
        @Test
        fun `changes the logo to the uploaded file, copied to its final key, logged`() {
            // given
            val account = accounts.anAccount()
            val owner = people.anOwner(account.id)
            val pending = uploaded(account.id, FileBytes.PNG)
            val id = CommandId.new(clock)

            // when
            val view =
                send(
                    ChangeLogo.Command(account.id, account.version, pending),
                    by = owner.actor,
                    commandId = id,
                )

            // then
            val logo = accounts.load(account.id).logo.shouldNotBeNull()
            logo.value shouldMatch
                Regex("^accounts/${account.id.value}/account/[0-9a-f-]{36}\\.png$")
            files.typeOf(logo) shouldBe FileType.PNG
            view.logoUrl shouldBe files.publicUrl(logo).toString()
            view.version shouldBe account.version + 1
            commands.logged(account.id, id)?.name shouldBe "account:logo:change"
        }

        @Test
        fun `stores the file as the type it really is, whatever was declared`() {
            // given
            val account = accounts.anAccount()
            val owner = people.anOwner(account.id)
            val pending = uploaded(account.id, FileBytes.WEBP)

            // when
            send(ChangeLogo.Command(account.id, account.version, pending), by = owner.actor)

            // then
            val logo = accounts.load(account.id).logo.shouldNotBeNull()
            logo.value.endsWith(".webp") shouldBe true
            files.typeOf(logo) shouldBe FileType.WEBP
        }

        @Test
        fun `replaces a logo, leaving the old file for the sweep`() {
            // given
            val old = FileKey("accounts/${UUID.randomUUID()}/account/${UUID.randomUUID()}.png")
            val account = accounts.anAccount(logo = old)
            files.put(old, FileBytes.PNG)
            val owner = people.anOwner(account.id)

            // when
            send(
                ChangeLogo.Command(
                    account.id,
                    account.version,
                    uploaded(account.id, FileBytes.JPEG),
                ),
                by = owner.actor,
            )

            // then
            val logo = accounts.load(account.id).logo.shouldNotBeNull()
            logo shouldNotBe old
            files.typeOf(logo) shouldBe FileType.JPEG
            files.files.containsKey(old) shouldBe true
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `nothing at the key is not uploaded`() {
            // given
            val account = accounts.anAccount()

            // when / then
            refusedOnKey(account.id, FileKeys.pending(account.id), "account.logo.not_uploaded")
        }

        @Test
        fun `a key from another account's pending prefix is not uploaded`() {
            // given
            val account = accounts.anAccount()
            val other = uploaded(accounts.anAccount().id, FileBytes.PNG)

            // when / then
            refusedOnKey(account.id, other, "account.logo.not_uploaded")
        }

        @Test
        fun `a key under the pending prefix but not of a pending key's shape is not uploaded`() {
            // given
            val account = accounts.anAccount()
            val odd = FileKey("${FileKeys.pendingPrefix(account.id)}nested/${UUID.randomUUID()}")
            files.put(odd, FileBytes.PNG)

            // when / then
            refusedOnKey(account.id, odd, "account.logo.not_uploaded")
        }

        @Test
        fun `a file replaced or deleted while it was checked is not uploaded`() {
            // given
            val account = accounts.anAccount()
            val pending = uploaded(account.id, FileBytes.PNG)
            files.replacedOnceDescribed(pending)

            // when / then
            refusedOnKey(account.id, pending, "account.logo.not_uploaded")
        }

        @Test
        fun `a file that isn't really a PNG, JPEG or WebP is the wrong type`() {
            // given
            val account = accounts.anAccount()

            // when / then
            refusedOnKey(account.id, uploaded(account.id, FileBytes.PDF), "account.logo.wrong_type")
        }

        @Test
        fun `a file over 2 MB is too large`() {
            // given
            val account = accounts.anAccount()
            val large = FileBytes.PNG + ByteArray(2 * 1024 * 1024)

            // when / then
            refusedOnKey(account.id, uploaded(account.id, large), "account.logo.too_large")
        }

        @Test
        fun `a version that moved on is stale, and the logo is kept`() {
            // given
            val account = accounts.anAccount()
            val owner = people.anOwner(account.id)

            // when
            val refusal =
                shouldThrow<Conflict> {
                    send(
                        ChangeLogo.Command(
                            account.id,
                            account.version + 1,
                            uploaded(account.id, FileBytes.PNG),
                        ),
                        by = owner.actor,
                    )
                }

            // then
            refusal.code.key shouldBe "conflict.stale"
            accounts.load(account.id).logo.shouldBeNull()
        }

        @Test
        fun `R2 not answering is unavailable, and nothing is written`() {
            // given
            val account = accounts.anAccount()
            val owner = people.anOwner(account.id)
            val pending = uploaded(account.id, FileBytes.PNG)
            val id = CommandId.new(clock)
            files.unavailableAt(pending)

            // when
            val refusal =
                shouldThrow<Unavailable> {
                    send(
                        ChangeLogo.Command(account.id, account.version, pending),
                        by = owner.actor,
                        commandId = id,
                    )
                }

            // then
            refusal.code.key shouldBe "server.unavailable"
            accounts.load(account.id).logo.shouldBeNull()
            commands.logged(account.id, id).shouldBeNull()
        }

        @Test
        fun `a person who isn't a member of the account`() {
            // given
            val account = accounts.anAccount()
            val stranger = people.anOwner(accounts.anAccount().id)

            // when / then
            shouldThrow<NotAllowed> {
                send(
                    ChangeLogo.Command(
                        account.id,
                        account.version,
                        uploaded(account.id, FileBytes.PNG),
                    ),
                    by = stranger.actor,
                )
            }
        }

        private fun refusedOnKey(
            account: AccountId,
            key: FileKey,
            code: String,
        ) {
            // given
            val owner = people.anOwner(account)

            // when
            val refusal =
                shouldThrow<Invalid> {
                    send(ChangeLogo.Command(account, 0, key), by = owner.actor)
                }

            // then
            refusal.errors.single().field shouldBe "key"
            refusal.errors
                .single()
                .code.key shouldBe code
            accounts.load(account).logo.shouldBeNull()
        }
    }

    private fun uploaded(
        account: AccountId,
        bytes: ByteArray,
    ): FileKey = FileKeys.pending(account).also { files.put(it, bytes) }
}
