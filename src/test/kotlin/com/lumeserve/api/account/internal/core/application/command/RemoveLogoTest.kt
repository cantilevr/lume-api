package com.lumeserve.api.account.internal.core.application.command

import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.Conflict
import com.lumeserve.api.platform.error.NotAllowed
import com.lumeserve.api.platform.files.FileBytes
import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.testing.fixtures.FakeFileStore
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import java.time.Clock
import java.util.UUID

@Import(AccountFixtures::class, IdentityFixtures::class, CommandRows::class)
class RemoveLogoTest(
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
        fun `removes the logo, raising the version, leaving its file for the sweep`() {
            // given
            val logo = FileKey("accounts/${UUID.randomUUID()}/account/${UUID.randomUUID()}.png")
            val account = accounts.anAccount(logo = logo)
            files.put(logo, FileBytes.PNG)
            val owner = people.anOwner(account.id)
            val id = CommandId.new(clock)

            // when
            val view =
                send(
                    RemoveLogo.Command(account.id, account.version),
                    by = owner.actor,
                    commandId = id,
                )

            // then
            view.logoUrl.shouldBeNull()
            view.version shouldBe account.version + 1
            accounts.load(account.id).logo.shouldBeNull()
            files.files.containsKey(logo) shouldBe true
            commands.logged(account.id, id)?.name shouldBe "account:logo:remove"
        }

        @Test
        fun `removing a logo the account doesn't have succeeds, writing nothing`() {
            // given
            val account = accounts.anAccount()
            val owner = people.anOwner(account.id)
            val before = commands.changes(account.id).size

            // when
            val view = send(RemoveLogo.Command(account.id, account.version), by = owner.actor)

            // then
            view.version shouldBe account.version
            commands.changes(account.id).size shouldBe before
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `a version that moved on is stale, and the logo is kept`() {
            // given
            val logo = FileKey("accounts/${UUID.randomUUID()}/account/${UUID.randomUUID()}.png")
            val account = accounts.anAccount(logo = logo)
            val owner = people.anOwner(account.id)

            // when
            val refusal =
                shouldThrow<Conflict> {
                    send(RemoveLogo.Command(account.id, account.version + 1), by = owner.actor)
                }

            // then
            refusal.code.key shouldBe "conflict.stale"
            accounts.load(account.id).logo shouldBe logo
        }

        @Test
        fun `a person who isn't a member of the account`() {
            // given
            val account = accounts.anAccount()
            val stranger = people.anOwner(accounts.anAccount().id)

            // when / then
            shouldThrow<NotAllowed> {
                send(RemoveLogo.Command(account.id, account.version), by = stranger.actor)
            }
        }
    }
}
