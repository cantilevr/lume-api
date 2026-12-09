package com.lumeserve.api.account.internal.core.application.command

import com.lumeserve.api.account.AccountApi
import com.lumeserve.api.account.internal.core.application.service.AccountStore
import com.lumeserve.api.account.internal.core.domain.AccountName
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.account.testing.AccountRows
import com.lumeserve.api.identity.IdentityApi
import com.lumeserve.api.identity.PersonName
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.PersonBuilder.Companion.randomEmail
import com.lumeserve.api.identity.testing.RequestedLinks
import com.lumeserve.api.notification.testing.FakeEmailSender
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.Conflict
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.error.NotFound
import com.lumeserve.api.platform.event.eventually
import com.lumeserve.api.platform.security.AdminActor
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.testing.fixtures.InCommand
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Module
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import java.time.Clock
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import com.lumeserve.api.identity.internal.core.domain.PersonName as DomainName

@Import(IdentityFixtures::class, AccountFixtures::class, CommandRows::class)
@Suppress("LongParameterList")
class InviteOwnerTest(
    dispatcher: Dispatcher,
    private val clock: Clock,
    private val accounts: AccountApi,
    private val identity: IdentityApi,
    private val people: PersonBuilder,
    private val requested: RequestedLinks,
    private val emails: FakeEmailSender,
    private val commands: CommandRows,
    private val store: AccountStore,
    private val calls: InCommand,
    private val rows: AccountRows,
) : UseCaseTest(dispatcher, clock) {
    @Nested
    inner class `A new email` {
        @Test
        fun `opens the account with its products, makes the person its owner and emails them`() {
            // given
            val email = randomEmail()

            // when
            val invited =
                invite(email, products = setOf(Module.CELLAR, Module.MENU), language = Language.EN)

            // then
            invited.created shouldBe true
            invited.products shouldBe setOf(Module.CELLAR, Module.MENU)
            accounts.get(invited.account).name shouldBe "Casa Ferreira"
            accounts.get(invited.account).products shouldBe setOf(Module.CELLAR, Module.MENU)
            identity.accountOwnedBy(email) shouldBe invited.account
            val owner = identity.person(requestedIn(invited.account).person)
            owner.name.value shouldBe "Ana Ferreira"
            owner.language shouldBe Language.EN
            eventually { emails.sentTo(email) shouldHaveSize 1 }
            emails.sentTo(email).single().subject shouldContain "Casa Ferreira"
        }

        @Test
        fun `opens an account with no products when none are given`() {
            // given
            val email = randomEmail()

            // when
            val invited = invite(email)

            // then
            invited.products shouldBe emptySet()
            accounts.get(invited.account).products shouldBe emptySet()
        }

        @Test
        fun `takes a person who already exists as they are, with no name`() {
            // given
            val existing = people.aPerson(name = DomainName.of("Rui Sousa"))

            // when
            val invited = invite(existing.person.email, ownerName = null)

            // then
            identity.accountOwnedBy(existing.person.email) shouldBe invited.account
            identity.person(existing.person.id).name.value shouldBe "Rui Sousa"
        }

        @Test
        fun `is logged under the new account, as the invite`() {
            // given
            val email = randomEmail()

            // when
            val invited = invite(email, products = setOf(Module.CELLAR))

            // then
            val logged =
                commands
                    .ids(
                        invited.account,
                    ).map { commands.logged(invited.account, CommandId(it)) }
            logged.map { it?.name } shouldContainExactly listOf("account:owners:invite")
            commands
                .changes(
                    invited.account,
                ).map { it.table }
                .toSet() shouldContainExactlyInAnyOrder
                setOf(
                    "account.account",
                    "account.account_product",
                    "account.account_language",
                    "identity.membership",
                )
        }

        @Test
        fun `is refused without an account name, and creates nothing`() {
            // given
            val email = randomEmail()

            // when
            val refused = shouldThrow<Invalid> { invite(email, accountName = null) }

            // then
            refused.errors.map { it.field to it.code.key } shouldContainExactly
                listOf("account.name" to "account.name.required")
            identity.accountOwnedBy(email).shouldBeNull()
        }

        @Test
        fun `is refused without the owner's name when the person is new, and creates nothing`() {
            // given
            val email = randomEmail()

            // when
            val refused = shouldThrow<Invalid> { invite(email, ownerName = null) }

            // then
            refused.errors.map { it.field to it.code.key } shouldContainExactly
                listOf("person.name" to "identity.person.name.required")
            identity.accountOwnedBy(email).shouldBeNull()
        }
    }

    @Nested
    inner class `An email that owns an account` {
        @Test
        fun `creates nothing new, and turns on only the products that aren't on`() {
            // given
            val email = randomEmail()
            val first = invite(email, products = setOf(Module.CELLAR))

            // when
            val again =
                invite(email, accountName = null, products = setOf(Module.CELLAR, Module.MENU))

            // then
            again.account shouldBe first.account
            again.created shouldBe false
            again.products shouldBe setOf(Module.CELLAR, Module.MENU)
            accounts.get(first.account).products shouldBe setOf(Module.CELLAR, Module.MENU)
        }

        @Test
        fun `ignores the names sent`() {
            // given
            val email = randomEmail()
            val first = invite(email)
            val owner = requestedIn(first.account).person

            // when
            invite(email, ownerName = PersonName.of("Other"), accountName = AccountName.of("Other"))

            // then
            accounts.get(first.account).name shouldBe "Casa Ferreira"
            identity.person(owner).name.value shouldBe "Ana Ferreira"
        }

        @Test
        fun `sends a new link, which cancels the previous one`() {
            // given
            val email = randomEmail()
            val first = invite(email)
            val previous = requestedIn(first.account).link
            eventually { emails.sentTo(email) shouldHaveSize 1 }

            // when
            invite(email, accountName = null)

            // then
            val latest = requestedIn(first.account).link
            identity.issueLink(previous).shouldBeNull()
            identity.issueLink(latest).shouldNotBeNull()
            eventually { emails.sentTo(email) shouldHaveSize 2 }
        }

        @Test
        fun `writes no account row when no product is new`() {
            // given
            val email = randomEmail()
            val first = invite(email, products = setOf(Module.CELLAR))
            val before = commands.changes(first.account).size

            // when
            invite(email, accountName = null, products = setOf(Module.CELLAR))

            // then
            val tables = commands.changes(first.account).drop(before).map { it.table }
            tables.filter { it.startsWith("account.") } shouldBe emptyList()
        }
    }

    @Nested
    inner class `Two invites for one email` {
        @Test
        fun `a resend waits for a writer holding the account, then turns its product on`() {
            // given
            val email = randomEmail()
            val account = invite(email, products = setOf(Module.CELLAR)).account
            val held = CountDownLatch(1)
            val release = CountDownLatch(1)
            val holder = AtomicInteger()
            val threads = Executors.newVirtualThreadPerTaskExecutor()
            val holding = threads.submit { rows.holdingLock(account, held, release, holder) }
            held.await(WAIT_SECONDS, TimeUnit.SECONDS) shouldBe true

            // when
            val resend =
                threads.submit<InviteOwner.Invited> {
                    invite(email, accountName = null, products = setOf(Module.MENU))
                }
            eventually { rows.waitingBehind(holder.get()) shouldBe 1 }
            release.countDown()

            // then
            holding.get(WAIT_SECONDS, TimeUnit.SECONDS)
            resend.get(WAIT_SECONDS, TimeUnit.SECONDS).products shouldBe
                setOf(Module.CELLAR, Module.MENU)
            threads.close()
        }

        @Test
        fun `the one that expected a new account is refused once the other opened it`() {
            // given
            val email = randomEmail()
            invite(email)
            val late = AccountId.new(clock)

            // when
            val refused =
                shouldThrow<Conflict> {
                    calls.inAccount(late) {
                        store.invite(late, command(email), expectsNew = true)
                    }
                }

            // then
            refused.code.key shouldBe "account.invite.in_progress"
            shouldThrow<NotFound> { accounts.get(late) }
        }
    }

    private fun invite(
        email: Email,
        ownerName: PersonName? = PersonName.of("Ana Ferreira"),
        language: Language = Language.PT,
        accountName: AccountName? = AccountName.of("Casa Ferreira"),
        products: Set<Module> = emptySet(),
    ): InviteOwner.Invited =
        send(command(email, ownerName, language, accountName, products), by = AdminActor)

    private fun command(
        email: Email,
        ownerName: PersonName? = PersonName.of("Ana Ferreira"),
        language: Language = Language.PT,
        accountName: AccountName? = AccountName.of("Casa Ferreira"),
        products: Set<Module> = emptySet(),
    ) = InviteOwner.Command(email, ownerName, language, accountName, products)

    private fun requestedIn(account: AccountId) = requested.latestIn(account).shouldNotBeNull()

    private companion object {
        const val WAIT_SECONDS = 10L
    }
}
