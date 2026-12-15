package com.lumeserve.api.account.internal.core.application.query

import com.lumeserve.api.account.internal.core.application.permission.AccountPermissions
import com.lumeserve.api.account.internal.core.application.view.AccountView
import com.lumeserve.api.account.internal.core.domain.AccountName
import com.lumeserve.api.account.internal.core.domain.PhoneNumber
import com.lumeserve.api.account.internal.core.domain.PublicAddress
import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.identity.testing.DeclaredTestPermissions
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.NotAllowed
import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.platform.security.AdminActor
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.FakeFileStore
import com.lumeserve.api.platform.testing.fixtures.module.TestPermissions
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.Module
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import java.time.Clock
import java.util.UUID

@Import(AccountFixtures::class, IdentityFixtures::class, DeclaredTestPermissions::class)
class GetAccountTest(
    dispatcher: Dispatcher,
    clock: Clock,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val files: FakeFileStore,
) : UseCaseTest(dispatcher, clock) {
    @Test
    fun `answers the account, with what its owner may do there`() {
        // given
        val logo = FileKey("accounts/logo-${UUID.randomUUID()}.png")
        val account =
            accounts.anAccount(
                name = AccountName.of("Casa Ferreira"),
                products = setOf(Module.CELLAR),
                logo = logo,
                whatsapp = PhoneNumber.of("+351 912 345 678"),
                address = PublicAddress.of("casa-ferreira-${UUID.randomUUID().toString().take(8)}"),
                languages = Languages.of(listOf(Language.EN, Language.PT)),
            )
        val owner = people.anOwner(account.id)

        // when
        val view = ask(GetAccount.Query(account.id), by = owner.actor)

        // then
        view shouldBe
            AccountView(
                account.id,
                "Casa Ferreira",
                files.publicUrl(logo).toString(),
                "+351912345678",
                setOf(Module.CELLAR),
                account.address?.value,
                Languages.of(listOf(Language.EN, Language.PT)),
                view.permissions,
                account.version,
            )
        view.permissions shouldContainAll AccountPermissions.roles + TestPermissions.WINES_ADD
    }

    @Test
    fun `answers no logo URL, no WhatsApp and no address when the account has none`() {
        // given
        val account = accounts.anAccount()
        val owner = people.anOwner(account.id)

        // when
        val view = ask(GetAccount.Query(account.id), by = owner.actor)

        // then
        view.logoUrl shouldBe null
        view.whatsapp shouldBe null
        view.address shouldBe null
    }

    @Test
    fun `leaves out the permissions of products that are off`() {
        // given
        val account = accounts.anAccount(products = emptySet())
        val owner = people.anOwner(account.id)

        // when
        val view = ask(GetAccount.Query(account.id), by = owner.actor)

        // then
        view.permissions shouldContain AccountPermissions.ACCOUNTS_VIEW
        view.permissions shouldNotContain TestPermissions.WINES_ADD
    }

    @Test
    fun `refuses a person who isn't a member of the account`() {
        // given
        val account = accounts.anAccount()
        val stranger = people.anOwner(accounts.anAccount().id)

        // when / then
        shouldThrow<NotAllowed> { ask(GetAccount.Query(account.id), by = stranger.actor) }
    }

    @Test
    fun `refuses the admin`() {
        // given
        val account = accounts.anAccount()

        // when / then
        shouldThrow<NotAllowed> { ask(GetAccount.Query(account.id), by = AdminActor) }
    }

    @Test
    fun `refuses a person asking for an account that doesn't exist, as for one not theirs`() {
        // given
        val owner = people.anOwner(accounts.anAccount().id)
        val missing = AccountId.new(Clock.systemUTC())

        // when / then
        shouldThrow<NotAllowed> { ask(GetAccount.Query(missing), by = owner.actor) }
    }
}
