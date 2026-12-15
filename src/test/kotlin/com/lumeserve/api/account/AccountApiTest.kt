package com.lumeserve.api.account

import com.lumeserve.api.account.internal.core.application.api.AccountApiImpl
import com.lumeserve.api.account.internal.core.application.permission.AccountPermissions
import com.lumeserve.api.account.internal.core.domain.PhoneNumber
import com.lumeserve.api.account.internal.core.domain.PublicAddress
import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.platform.error.NotFound
import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.platform.jobs.AccountDirectory
import com.lumeserve.api.platform.security.AdminActor
import com.lumeserve.api.platform.security.PermissionCatalogue
import com.lumeserve.api.platform.security.ProductGate
import com.lumeserve.api.platform.security.SystemActor
import com.lumeserve.api.platform.testing.fixtures.FakeFileStore
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.Module
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import java.util.UUID

@SpringBootTest
@Import(TestDatabase::class, TestClock::class, FakeFileStore::class, AccountFixtures::class)
class AccountApiTest(
    private val api: AccountApi,
    private val productGate: ProductGate,
    private val directory: AccountDirectory,
    private val builder: AccountBuilder,
    private val catalogue: PermissionCatalogue,
) {
    @Nested
    inner class Get {
        @Test
        fun `answers the account's name, logo URL, WhatsApp, products and languages`() {
            // given
            val account =
                builder.anAccount(
                    products = setOf(Module.CELLAR, Module.MENU),
                    logo = FileKey("accounts/a/account/logo.png"),
                    whatsapp = PhoneNumber.of("+351912345678"),
                    languages = Languages.of(listOf(Language.EN, Language.PT)),
                )

            // when
            val summary = api.get(account.id)

            // then
            summary shouldBe
                AccountSummary(
                    account.id,
                    account.name.value,
                    "https://files.test/accounts/a/account/logo.png",
                    "+351912345678",
                    setOf(Module.CELLAR, Module.MENU),
                    Languages.of(listOf(Language.EN, Language.PT)),
                )
        }

        @Test
        fun `answers no logo URL or WhatsApp when the account has none`() {
            // given
            val account = builder.anAccount()

            // when
            val summary = api.get(account.id)

            // then
            summary.logoUrl shouldBe null
            summary.whatsapp shouldBe null
            summary.products shouldBe emptySet()
        }

        @Test
        fun `refuses an account that doesn't exist`() {
            // when
            val refused = shouldThrow<NotFound> { api.get(AccountId(UUID.randomUUID())) }

            // then
            refused.code.key shouldBe "account.account.not_found"
        }
    }

    @Nested
    inner class ByAddress {
        @Test
        fun `answers the account with that address`() {
            // given
            val address = anAddress()
            val account = builder.anAccount(address = PublicAddress.of(address))

            // when
            val found = api.byAddress(address)

            // then
            found shouldBe account.id
        }

        @Test
        fun `finds the account by the address in another case`() {
            // given
            val address = anAddress()
            val account = builder.anAccount(address = PublicAddress.of(address))

            // when
            val found = api.byAddress(address.uppercase())

            // then
            found shouldBe account.id
        }

        @Test
        fun `answers none for an address no account has`() {
            // when
            val found = api.byAddress(anAddress())

            // then
            found shouldBe null
        }

        @Test
        fun `answers none for an invalid address, never a refusal`() {
            // when
            val found = api.byAddress("not an address!")

            // then
            found shouldBe null
        }

        private fun anAddress(): String = "casa-${UUID.randomUUID().toString().take(8)}"
    }

    @Nested
    inner class HasProduct {
        @Test
        fun `answers whether the account has the product on`() {
            // given
            val account = builder.anAccount(products = setOf(Module.CELLAR))

            // when
            val cellar = productGate.hasProduct(account.id, Module.CELLAR)
            val menu = productGate.hasProduct(account.id, Module.MENU)

            // then
            cellar shouldBe true
            menu shouldBe false
        }

        @Test
        fun `answers no for an account that doesn't exist`() {
            // when
            val has = productGate.hasProduct(AccountId(UUID.randomUUID()), Module.CELLAR)

            // then
            has shouldBe false
        }

        @Test
        fun `is account's gate`() {
            // then
            productGate.shouldBeInstanceOf<AccountApiImpl>()
        }
    }

    @Nested
    inner class Permissions {
        @Test
        fun `the gate knows account's permissions`() {
            // then
            catalogue.roles shouldContainAll AccountPermissions.roles
            catalogue.own(AdminActor) shouldContainAll AccountPermissions.admin
            catalogue.own(SystemActor) shouldContainAll AccountPermissions.system
        }
    }

    @Nested
    inner class OpenAccounts {
        @Test
        fun `lists every account, ordered by id`() {
            // given
            val first = builder.anAccount()
            val second = builder.anAccount()

            // when
            val open = directory.openAccounts()

            // then
            open shouldContainAll listOf(first.id, second.id)
            open.map { it.value } shouldBe open.map { it.value }.sorted()
        }

        @Test
        fun `is account's directory`() {
            // then
            directory.shouldBeInstanceOf<AccountApiImpl>()
        }
    }
}
