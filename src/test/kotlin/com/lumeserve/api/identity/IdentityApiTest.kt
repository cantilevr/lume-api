package com.lumeserve.api.identity

import com.lumeserve.api.identity.events.SignInLinkRequested
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.LinkRows
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.PersonBuilder.Companion.randomEmail
import com.lumeserve.api.identity.testing.RequestedLinks
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.event.eventually
import com.lumeserve.api.platform.testing.IntegrationTest
import com.lumeserve.api.platform.testing.fixtures.FakeFileStore
import com.lumeserve.api.platform.testing.fixtures.InCommand
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.MagicLinkId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldMatch
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import java.security.MessageDigest
import java.time.Duration
import java.util.Base64
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import com.lumeserve.api.identity.internal.core.domain.PersonName as DomainName

@IntegrationTest
@SpringBootTest
@Import(TestDatabase::class, TestClock::class, FakeFileStore::class, IdentityFixtures::class)
class IdentityApiTest(
    private val api: IdentityApi,
    private val builder: PersonBuilder,
    private val calls: InCommand,
    private val links: LinkRows,
    private val clock: TestClock,
    private val requested: RequestedLinks,
) {
    @Nested
    inner class AccountOwnedBy {
        @Test
        fun `answers the account the email owns`() {
            // given
            val account = anAccount()
            val owner = builder.anOwner(account)

            // when
            val owned = api.accountOwnedBy(owner.person.email)

            // then
            owned shouldBe account
        }

        @Test
        fun `answers the same inside another account's transaction`() {
            // given
            val account = anAccount()
            val owner = builder.anOwner(account)

            // when
            val owned = calls.inAccount(anAccount()) { api.accountOwnedBy(owner.person.email) }

            // then
            owned shouldBe account
        }

        @Test
        fun `answers none for an email nobody has`() {
            // when
            val owned = api.accountOwnedBy(randomEmail())

            // then
            owned.shouldBeNull()
        }

        @Test
        fun `answers none for a person who owns no account`() {
            // given
            val person = builder.aPerson()

            // when
            val owned = api.accountOwnedBy(person.person.email)

            // then
            owned.shouldBeNull()
        }
    }

    @Nested
    inner class OwnersOf {
        @Test
        fun `answers each account's owners' emails, sorted`() {
            // given
            val first = anAccount()
            val second = anAccount()
            val token = UUID.randomUUID()
            val later = builder.aPerson(email = Email.of("b-$token@example.com"))
            val earlier = builder.aPerson(email = Email.of("a-$token@example.com"))
            builder.makeOwner(first, later)
            builder.makeOwner(first, earlier)
            val only = builder.anOwner(second)

            // when
            val owners = api.ownersOf(listOf(first, second))

            // then
            owners shouldBe
                mapOf(
                    first to listOf(earlier.person.email, later.person.email),
                    second to listOf(only.person.email),
                )
        }

        @Test
        fun `leaves out an account with no owner`() {
            // given
            val owned = anAccount()
            val owner = builder.anOwner(owned)

            // when
            val owners = api.ownersOf(listOf(owned, anAccount()))

            // then
            owners shouldBe mapOf(owned to listOf(owner.person.email))
        }
    }

    @Nested
    inner class InviteOwner {
        @Test
        fun `creates the person and their owner membership`() {
            // given
            val account = anAccount()
            val email = randomEmail()

            // when
            val invited = invite(account, email, "Ana Sousa", Language.EN)

            // then
            api.accountOwnedBy(email) shouldBe account
            api.person(invited.person) shouldBe
                PersonSummary(invited.person, PersonName.of("Ana Sousa"), email, Language.EN)
        }

        @Test
        fun `keeps a person who already exists, as they are`() {
            // given
            val account = anAccount()
            val existing = builder.aPerson(name = DomainName.of("Old Name"), language = Language.PT)

            // when
            val invited = invite(account, existing.person.email, "New Name", Language.EN)

            // then
            invited.person shouldBe existing.person.id
            api.person(existing.person.id).name shouldBe PersonName.of("Old Name")
            api.person(existing.person.id).language shouldBe Language.PT
            api.accountOwnedBy(existing.person.email) shouldBe account
        }

        @Test
        fun `keeps an owner membership that already exists`() {
            // given
            val account = anAccount()
            val owner = builder.anOwner(account)

            // when
            invite(account, owner.person.email)

            // then
            api.accountOwnedBy(owner.person.email) shouldBe account
        }

        @Test
        fun `creates a requested invite link and publishes that it was requested`() {
            // given
            val account = anAccount()

            // when
            val invited = invite(account, randomEmail())

            // then
            invited.purpose shouldBe LinkPurpose.INVITE
            invited.account shouldBe account
            invited.header.accountId shouldBe account
            api.issueLink(invited.link).shouldNotBeNull().purpose shouldBe LinkPurpose.INVITE
        }

        @Test
        fun `cancels the person's links that are still open`() {
            // given
            val account = anAccount()
            val email = randomEmail()
            val requested = invite(account, email).link
            val issued = invite(account, email).link.also { api.issueLink(it).shouldNotBeNull() }

            // when
            val latest = invite(account, email).link

            // then
            api.issueLink(requested).shouldBeNull()
            api.issueLink(issued).shouldBeNull()
            api.issueLink(latest).shouldNotBeNull()
        }

        @Test
        fun `writes in the caller's transaction, so it's undone with it`() {
            // given
            val account = anAccount()
            val email = randomEmail()

            // when
            shouldThrowAny {
                calls.inAccount(account) {
                    api.inviteOwner(account, email, PersonName.of("Ana"), Language.PT)
                    error("the caller fails after inviting")
                }
            }

            // then
            api.accountOwnedBy(email).shouldBeNull()
            requested.latestIn(account).shouldBeNull()
        }

        @Test
        fun `refuses a new person with no name, as a field error`() {
            // given
            val account = anAccount()
            val email = randomEmail()

            // when
            val refused =
                shouldThrow<Invalid> {
                    calls.inAccount(account) { api.inviteOwner(account, email, null, Language.PT) }
                }

            // then
            refused.errors.map { it.field to it.code.key } shouldContainExactly
                listOf("person.name" to "identity.person.name.required")
            api.accountOwnedBy(email).shouldBeNull()
        }

        @Test
        fun `takes no name for a person who already exists`() {
            // given
            val account = anAccount()
            val existing = builder.aPerson()

            // when
            calls.inAccount(account) {
                api.inviteOwner(account, existing.person.email, null, Language.EN)
            }

            // then
            api.accountOwnedBy(existing.person.email) shouldBe account
            api.person(existing.person.id).name.value shouldBe existing.person.name.value
        }

        @Test
        fun `waits for a link being issued, then cancels it`() {
            // given
            val account = anAccount()
            val person = builder.aPerson()
            val email = person.person.email
            val link = builder.aRequestedLink(person, LinkPurpose.INVITE)
            val held = CountDownLatch(1)
            val release = CountDownLatch(1)
            val pool = Executors.newFixedThreadPool(2)
            val holder = AtomicInteger()
            val issuing = pool.submit { links.issuingHeld(link, held, release, holder) }
            held.await(WAIT_SECONDS, TimeUnit.SECONDS) shouldBe true

            // when
            val inviting = pool.submit<SignInLinkRequested> { invite(account, email) }
            eventually { links.waitingBehind(holder.get()) shouldBe 1 }
            release.countDown()
            issuing.get()
            val latest = inviting.get(WAIT_SECONDS, TimeUnit.SECONDS)
            pool.close()

            // then
            api.issueLink(link).shouldBeNull()
            api.issueLink(latest.link).shouldNotBeNull()
        }

        @Test
        fun `waits for a sign-in link being asked for, then cancels it`() {
            // given
            val account = anAccount()
            val person = builder.aPerson()
            val email = person.person.email
            val held = CountDownLatch(1)
            val release = CountDownLatch(1)
            val pool = Executors.newFixedThreadPool(2)
            val holder = AtomicInteger()
            val requesting = pool.submit { links.requestingHeld(email, held, release, holder) }
            held.await(WAIT_SECONDS, TimeUnit.SECONDS) shouldBe true

            // when
            val inviting = pool.submit<SignInLinkRequested> { invite(account, email) }
            eventually { links.waitingBehind(holder.get()) shouldBe 1 }
            release.countDown()
            requesting.get()
            val latest = inviting.get(WAIT_SECONDS, TimeUnit.SECONDS)
            pool.close()

            // then
            val signIn =
                requested.allFor(person.person.id).first {
                    it.purpose ==
                        LinkPurpose.SIGN_IN
                }
            api.issueLink(signIn.link).shouldBeNull()
            api.issueLink(latest.link).shouldNotBeNull()
        }
    }

    @Nested
    inner class IssueLink {
        @Test
        fun `issues the link with a new token, storing only its hash`() {
            // given
            val link = anInviteLink()

            // when
            val issued = api.issueLink(link).shouldNotBeNull()

            // then
            issued.link shouldBe link
            issued.token shouldMatch Regex("[A-Za-z0-9_-]{43}")
            issued.issuedAt shouldBe clock.now()
            issued.expiresAt shouldBe issued.issuedAt + Duration.ofDays(7)
            links.tokenHashOf(link).shouldNotBeNull().toList() shouldContainExactly
                sha256(issued.token).toList()
        }

        @Test
        fun `issues an unused link again with a new token`() {
            // given
            val link = anInviteLink()
            val first = api.issueLink(link).shouldNotBeNull()

            // when
            val second = api.issueLink(link).shouldNotBeNull()

            // then
            second.token shouldNotBe first.token
            links.tokenHashOf(link).shouldNotBeNull().toList() shouldContainExactly
                sha256(second.token).toList()
        }

        @Test
        fun `answers none for a cancelled link`() {
            // given
            val cancelled = anInviteLink()
            builder.cancelLink(cancelled)

            // when
            val issued = api.issueLink(cancelled)

            // then
            issued.shouldBeNull()
            links.tokenHashOf(cancelled).shouldBeNull()
        }

        @Test
        fun `answers none for a used link`() {
            // given
            val link = anInviteLink()
            val first = api.issueLink(link).shouldNotBeNull()
            links.markUsed(link, clock.instant())

            // when
            val issued = api.issueLink(link)

            // then
            issued.shouldBeNull()
            links.tokenHashOf(link).shouldNotBeNull().toList() shouldContainExactly
                sha256(first.token).toList()
        }

        @Test
        fun `answers none for a link that doesn't exist`() {
            // when
            val issued = api.issueLink(MagicLinkId(UUID.randomUUID()))

            // then
            issued.shouldBeNull()
        }
    }

    @Nested
    inner class Person {
        @Test
        fun `answers the person's name, email and language`() {
            // given
            val person = builder.aPerson(name = DomainName.of("Rui Lopes"), language = Language.EN)

            // when
            val summary = api.person(person.person.id)

            // then
            summary shouldBe
                PersonSummary(
                    person.person.id,
                    PersonName.of("Rui Lopes"),
                    person.person.email,
                    Language.EN,
                )
        }
    }

    private fun invite(
        account: AccountId,
        email: Email,
        name: String = "Ana Sousa",
        language: Language = Language.PT,
    ): SignInLinkRequested {
        calls.inAccount(account) { api.inviteOwner(account, email, PersonName.of(name), language) }
        return requestedFor(account)
    }

    private fun requestedFor(account: AccountId): SignInLinkRequested =
        requested.latestIn(account).shouldNotBeNull()

    private fun anInviteLink(): MagicLinkId =
        builder.aRequestedLink(builder.aPerson(), LinkPurpose.INVITE)

    private fun anAccount() = AccountId(UUID.randomUUID())

    private companion object {
        const val WAIT_SECONDS = 10L
    }

    private fun sha256(token: String): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(Base64.getUrlDecoder().decode(token))
}
