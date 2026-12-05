package com.lumeserve.api.account.internal.core.application.command

import com.lumeserve.api.account.internal.core.domain.AccountName
import com.lumeserve.api.account.internal.core.domain.PhoneNumber
import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.Conflict
import com.lumeserve.api.platform.error.NotAllowed
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.web.Change
import com.lumeserve.api.shared.AccountId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import java.time.Clock

@Import(AccountFixtures::class, IdentityFixtures::class, CommandRows::class)
class ChangeAccountDetailsTest(
    dispatcher: Dispatcher,
    private val clock: Clock,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val commands: CommandRows,
) : UseCaseTest(dispatcher, clock) {
    @Nested
    inner class `An owner` {
        @Test
        fun `changes the name and the WhatsApp, raising the version, logged under its name`() {
            // given
            val account = accounts.anAccount(name = AccountName.of("Tasca"))
            val owner = people.anOwner(account.id)
            val before = commands.changes(account.id).size
            val id = CommandId.new(clock)

            // when
            val view =
                send(
                    command(
                        account.id,
                        account.version,
                        name = Change.Set(AccountName.of("Casa Ferreira")),
                        whatsapp = Change.Set(PhoneNumber.of("+351912345678")),
                    ),
                    by = owner.actor,
                    commandId = id,
                )

            // then
            view.name shouldBe "Casa Ferreira"
            view.whatsapp shouldBe "+351912345678"
            view.version shouldBe account.version + 1
            val stored = accounts.load(account.id)
            stored.name.value shouldBe "Casa Ferreira"
            stored.whatsapp?.international shouldBe "+351912345678"
            stored.version shouldBe account.version + 1
            commands.logged(account.id, id)?.name shouldBe "account:details:change"
            commands
                .changes(account.id)
                .drop(before)
                .map { it.command to it.table } shouldContainExactly listOf(id to "account.account")
        }

        @Test
        fun `removes the WhatsApp with a clear, keeping the name it left out`() {
            // given
            val account =
                accounts.anAccount(
                    name = AccountName.of("Tasca"),
                    whatsapp = PhoneNumber.of("+351912345678"),
                )
            val owner = people.anOwner(account.id)

            // when
            val view =
                send(
                    command(account.id, account.version, whatsapp = Change.Clear),
                    by = owner.actor,
                )

            // then
            view.name shouldBe "Tasca"
            view.whatsapp.shouldBeNull()
            accounts.load(account.id).whatsapp.shouldBeNull()
        }

        @Test
        fun `changes nothing when every field is kept or the same, writing nothing`() {
            // given
            val account = accounts.anAccount(name = AccountName.of("Tasca"))
            val owner = people.anOwner(account.id)
            val before = commands.changes(account.id).size

            // when
            val view =
                send(
                    command(
                        account.id,
                        account.version,
                        name = Change.Set(AccountName.of("Tasca")),
                    ),
                    by = owner.actor,
                )

            // then
            view.version shouldBe account.version
            commands.changes(account.id).size shouldBe before
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `a version that moved on is stale, and nothing is written`() {
            // given
            val account = accounts.anAccount(name = AccountName.of("Tasca"))
            val owner = people.anOwner(account.id)
            val before = commands.changes(account.id).size

            // when
            val refusal =
                shouldThrow<Conflict> {
                    send(
                        command(
                            account.id,
                            account.version - 1,
                            name = Change.Set(AccountName.of("Casa Ferreira")),
                        ),
                        by = owner.actor,
                    )
                }

            // then
            refusal.code.key shouldBe "conflict.stale"
            accounts.load(account.id).name.value shouldBe "Tasca"
            commands.changes(account.id).size shouldBe before
        }

        @Test
        fun `a version that moved on is stale even when nothing would change`() {
            // given
            val account = accounts.anAccount()
            val owner = people.anOwner(account.id)

            // when / then
            shouldThrow<Conflict> {
                send(command(account.id, account.version + 1), by = owner.actor)
            }
        }

        @Test
        fun `a person who isn't a member of the account is refused`() {
            // given
            val account = accounts.anAccount()
            val stranger = people.anOwner(accounts.anAccount().id)

            // when / then
            shouldThrow<NotAllowed> {
                send(command(account.id, account.version), by = stranger.actor)
            }
        }
    }

    private fun command(
        account: AccountId,
        version: Long,
        name: Change<AccountName> = Change.Keep,
        whatsapp: Change<PhoneNumber?> = Change.Keep,
    ) = ChangeAccountDetails.Command(account, version, name, whatsapp)
}
