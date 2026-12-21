package com.lumeserve.api.notification.internal.core.application.command

import com.lumeserve.api.account.internal.core.domain.AccountName
import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.identity.IdentityApi
import com.lumeserve.api.identity.LinkPurpose
import com.lumeserve.api.identity.PersonName
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.LinkRows
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.identity.testing.PersonBuilder.Companion.randomEmail
import com.lumeserve.api.identity.testing.TestPerson
import com.lumeserve.api.notification.internal.core.domain.OutgoingEmail
import com.lumeserve.api.notification.testing.FakeEmailSender
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.event.eventually
import com.lumeserve.api.platform.security.SystemActor
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.InCommand
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.MagicLinkId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import java.security.MessageDigest
import java.time.Clock
import java.util.Base64
import java.util.UUID
import com.lumeserve.api.identity.internal.core.domain.PersonName as DomainName

@Import(IdentityFixtures::class, AccountFixtures::class)
class SendSignInEmailTest(
    dispatcher: Dispatcher,
    clock: Clock,
    private val people: PersonBuilder,
    private val accounts: AccountBuilder,
    private val links: LinkRows,
    private val calls: InCommand,
    private val identity: IdentityApi,
    private val emails: FakeEmailSender,
) : UseCaseTest(dispatcher, clock) {
    @Test
    fun `sends a sign-in link in Portuguese, greeting the person by name`() {
        // given
        val person = aPerson(Language.PT)
        val link = people.aRequestedLink(person)

        // when
        send(
            SendSignInEmail.Command(person.id, link, LinkPurpose.SIGN_IN, null, null),
            by = SystemActor,
        )

        // then
        val email = emails.sentTo(person.person.email).single()
        email.subject shouldBe "O seu link para entrar no lume"
        email.text shouldContain "Olá ${person.person.name.value}"
        email.link shouldBe link
        tokenIn(email).also { email.linksTo(it) }.hashMatches(link)
    }

    @Test
    fun `sends a sign-in link in English to a person who reads English`() {
        // given
        val person = aPerson(Language.EN)
        val link = people.aRequestedLink(person)

        // when
        send(
            SendSignInEmail.Command(person.id, link, LinkPurpose.SIGN_IN, null, null),
            by = SystemActor,
        )

        // then
        val email = emails.sentTo(person.person.email).single()
        email.subject shouldBe "Your link to sign in to lume"
        email.text shouldContain "Hi ${person.person.name.value}"
        tokenIn(email).hashMatches(link)
    }

    @Test
    fun `a sign-in link asked from the connect page returns to its authorization`() {
        // given
        val person = aPerson(Language.EN)
        val link = people.aRequestedLink(person)
        val authorization = UUID.randomUUID()

        // when
        send(
            SendSignInEmail.Command(person.id, link, LinkPurpose.SIGN_IN, null, authorization),
            by = SystemActor,
        )

        // then
        val email = emails.sentTo(person.person.email).single()
        tokenIn(email, "?authorization=$authorization").hashMatches(link)
        email.html shouldContain "$SIGN_IN?authorization&#x3D;$authorization#token&#x3D;"
    }

    @Test
    fun `an invite's email names the account`() {
        // given
        val account = accounts.anAccount(name = AccountName.of("Tasca do Rui")).id
        val person = aPerson(Language.EN)
        val link = people.aRequestedLink(person, LinkPurpose.INVITE)

        // when
        send(
            SendSignInEmail.Command(person.id, link, LinkPurpose.INVITE, account, null),
            by = SystemActor,
        )

        // then
        val email = emails.sentTo(person.person.email).single()
        email.subject shouldBe "You're invited to Tasca do Rui on lume"
        email.text shouldContain "you can now manage Tasca do Rui on lume"
        tokenIn(email).hashMatches(link)
    }

    @Test
    fun `a link cancelled before sending sends nothing`() {
        // given
        val person = aPerson(Language.PT)
        val link = people.aRequestedLink(person)
        people.cancelLink(link)

        // when
        send(
            SendSignInEmail.Command(person.id, link, LinkPurpose.SIGN_IN, null, null),
            by = SystemActor,
        )

        // then
        emails.sentTo(person.person.email).shouldBeEmpty()
        links.tokenHashOf(link) shouldBe null
    }

    @Test
    fun `a failed send throws, and the next try sends a newly issued link under a new key`() {
        // given
        val person = aPerson(Language.PT)
        val link = people.aRequestedLink(person)
        val command = SendSignInEmail.Command(person.id, link, LinkPurpose.SIGN_IN, null, null)
        emails.failNextTo(person.person.email)

        // when
        shouldThrow<IllegalStateException> { send(command, by = SystemActor) }
        val afterFailure = links.tokenHashOf(link).shouldNotBeNull()
        send(command, by = SystemActor)

        // then
        val email = emails.sentTo(person.person.email).single()
        tokenIn(email).hashMatches(link)
        links.tokenHashOf(link).shouldNotBeNull().toList() shouldNotBe afterFailure.toList()
    }

    @Test
    fun `an invite sends its email once the link is requested`() {
        // given
        val account = accounts.anAccount().id
        val email = randomEmail()

        // when
        calls.inAccount(account) {
            identity.inviteOwner(account, email, PersonName.of("Ana Sousa"), Language.PT)
        }

        // then
        eventually { emails.sentTo(email) shouldHaveSize 1 }
        val sent = emails.sentTo(email).single()
        sent.subject shouldContain "Tem um convite para"
        sent.text shouldContain "$SIGN_IN#token="
    }

    private fun aPerson(language: Language): TestPerson =
        people.aPerson(name = DomainName.of("Rui ${UUID.randomUUID()}"), language = language)

    private val TestPerson.id get() = person.id

    private fun tokenIn(
        email: OutgoingEmail,
        query: String = "",
    ): String {
        val prefix = "$SIGN_IN$query#token="
        email.text shouldContain prefix
        return email.text.substringAfter(prefix).takeWhile { it.isLetterOrDigit() || it in "-_" }
    }

    private fun OutgoingEmail.linksTo(token: String) {
        html shouldContain "$SIGN_IN#token&#x3D;$token"
    }

    private fun String.hashMatches(link: MagicLinkId) {
        links.tokenHashOf(link).shouldNotBeNull().toList() shouldContainExactly
            sha256(this).toList()
    }

    private fun sha256(token: String): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(Base64.getUrlDecoder().decode(token))

    private companion object {
        const val SIGN_IN = "https://console.lumeserve.test/sign-in"
    }
}
