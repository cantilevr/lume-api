package com.lumeserve.api.account.internal.core.application.command

import com.lumeserve.api.account.events.LanguagesChanged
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
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Languages
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.test.context.event.ApplicationEvents
import org.springframework.test.context.event.RecordApplicationEvents
import java.time.Clock

@RecordApplicationEvents
@Import(AccountFixtures::class, IdentityFixtures::class, CommandRows::class)
class ChangeLanguagesTest(
    dispatcher: Dispatcher,
    private val clock: Clock,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val commands: CommandRows,
) : UseCaseTest(dispatcher, clock) {
    @Nested
    inner class `An owner` {
        @Test
        fun `sets the languages, order included, raising the version, logged under its name`() {
            // given
            val account = accounts.anAccount()
            val owner = people.anOwner(account.id)
            val id = CommandId.new(clock)

            // when
            val view =
                send(
                    command(account.id, account.version, Language.EN, Language.PT),
                    by = owner.actor,
                    commandId = id,
                )

            // then
            view.languages.values shouldContainExactly listOf(Language.EN, Language.PT)
            view.version shouldBe account.version + 1
            val stored = accounts.load(account.id)
            stored.languages.values shouldContainExactly listOf(Language.EN, Language.PT)
            stored.version shouldBe account.version + 1
            commands.logged(account.id, id)?.name shouldBe "account:languages:change"
        }

        @Test
        fun `publishes LanguagesChanged naming the languages removed`(events: ApplicationEvents) {
            // given
            val account =
                accounts.anAccount(languages = Languages.of(listOf(Language.PT, Language.EN)))
            val owner = people.anOwner(account.id)

            // when
            send(command(account.id, account.version, Language.EN), by = owner.actor)

            // then
            val published = events.stream(LanguagesChanged::class.java).toList()
            published.single().removed shouldContainExactly listOf(Language.PT)
            published.single().header.accountId shouldBe account.id
        }

        @Test
        fun `names none removed when it only adds a language or swaps the main one`(
            events: ApplicationEvents,
        ) {
            // given
            val account = accounts.anAccount()
            val owner = people.anOwner(account.id)

            // when
            send(command(account.id, account.version, Language.PT, Language.EN), by = owner.actor)
            send(
                command(account.id, account.version + 1, Language.EN, Language.PT),
                by = owner.actor,
            )

            // then
            val published = events.stream(LanguagesChanged::class.java).toList()
            published.map { it.removed } shouldContainExactly listOf(emptyList(), emptyList())
        }

        @Test
        fun `sending the same languages changes nothing and publishes nothing`(
            events: ApplicationEvents,
        ) {
            // given
            val account = accounts.anAccount()
            val owner = people.anOwner(account.id)
            val before = commands.changes(account.id).size

            // when
            val view = send(command(account.id, account.version, Language.PT), by = owner.actor)

            // then
            view.version shouldBe account.version
            commands.changes(account.id).size shouldBe before
            events.stream(LanguagesChanged::class.java).toList().shouldBeEmpty()
        }
    }

    @Nested
    inner class Refused {
        @Test
        fun `a version that moved on is stale, and nothing is written or published`(
            events: ApplicationEvents,
        ) {
            // given
            val account = accounts.anAccount()
            val owner = people.anOwner(account.id)

            // when
            val refusal =
                shouldThrow<Conflict> {
                    send(command(account.id, account.version + 1, Language.EN), by = owner.actor)
                }

            // then
            refusal.code.key shouldBe "conflict.stale"
            accounts.load(account.id).languages shouldBe Languages.DEFAULT
            events.stream(LanguagesChanged::class.java).toList().shouldBeEmpty()
        }

        @Test
        fun `a person who isn't a member of the account is refused`() {
            // given
            val account = accounts.anAccount()
            val stranger = people.anOwner(accounts.anAccount().id)

            // when / then
            shouldThrow<NotAllowed> {
                send(command(account.id, account.version, Language.EN), by = stranger.actor)
            }
        }
    }

    private fun command(
        account: AccountId,
        version: Long,
        vararg languages: Language,
    ) = ChangeLanguages.Command(account, version, Languages.of(languages.toList()))
}
