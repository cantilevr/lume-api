package com.lumeserve.api.account.internal.core.application.query

import com.lumeserve.api.account.internal.core.application.view.AdminAccountView
import com.lumeserve.api.account.internal.core.domain.Account
import com.lumeserve.api.account.internal.core.domain.AccountName
import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.account.testing.AccountRows
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.error.NotAllowed
import com.lumeserve.api.platform.security.AdminActor
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.web.Cursor
import com.lumeserve.api.platform.web.Page
import com.lumeserve.api.platform.web.PageRequest
import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.Module
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.context.annotation.Import
import java.text.Collator
import java.time.Clock
import java.util.Locale
import java.util.UUID

@Import(AccountFixtures::class, IdentityFixtures::class)
class ListAccountsTest(
    dispatcher: Dispatcher,
    clock: Clock,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
    private val rows: AccountRows,
) : UseCaseTest(dispatcher, clock) {
    @Nested
    inner class `Each account` {
        @Test
        fun `comes with its owners' emails, its products and when it opened`() {
            // given
            val prefix = uniquePrefix()
            val account =
                accounts.anAccount(
                    name = AccountName.of("$prefix Tasca"),
                    products = setOf(Module.MENU, Module.CELLAR),
                )
            val token = UUID.randomUUID()
            val second = people.aPerson(email = Email.of("a-$token@example.com"))
            val first = people.aPerson(email = Email.of("b-$token@example.com"))
            people.makeOwner(account.id, first)
            people.makeOwner(account.id, second)

            // when
            val page = list(PageRequest(before(prefix), 1, false))

            // then
            page.items shouldContainExactly
                listOf(
                    AdminAccountView(
                        account.id,
                        "$prefix Tasca",
                        listOf(second.person.email, first.person.email),
                        setOf(Module.CELLAR, Module.MENU),
                        account.openedAt,
                    ),
                )
        }

        @Test
        fun `with no owner and no product, has neither`() {
            // given
            val prefix = uniquePrefix()
            val account = accounts.anAccount(name = AccountName.of("$prefix Vazia"))

            // when
            val page = list(PageRequest(before(prefix), 1, false))

            // then
            val item = page.items.single()
            item.id shouldBe account.id
            item.owners.shouldBeEmpty()
            item.products.shouldBeEmpty()
        }
    }

    @Nested
    inner class Order {
        @Test
        fun `is by name as Portuguese sorts it, ignoring case and accents, same names by id`() {
            // given
            val prefix = uniquePrefix()
            val made =
                listOf("Casa", "bistro", "Ádega", "Bistrô", "adega", "Adega", "Doca")
                    .map { accounts.anAccount(name = AccountName.of("$prefix $it")) }

            // when
            val page = list(PageRequest(before(prefix), made.size, false))

            // then
            page.items.map { it.id } shouldContainExactly made.sortedWith(PORTUGUESE).map { it.id }
        }
    }

    @Nested
    inner class Paging {
        @Test
        fun `goes through every account once, page after page`() {
            // given
            val prefix = uniquePrefix()
            val made =
                listOf("Adega", "Casa", "casa", "Cása", "Doca")
                    .map { accounts.anAccount(name = AccountName.of("$prefix $it")) }

            // when
            val first = list(PageRequest(before(prefix), 2, false))
            val second = list(PageRequest(first.next, 2, false))
            val third = list(PageRequest(second.next, 1, false))

            // then
            first.next.shouldNotBeNull()
            second.next.shouldNotBeNull()
            (first.items + second.items + third.items).map { it.id } shouldContainExactly
                made.sortedWith(PORTUGUESE).map { it.id }
        }

        @Test
        fun `answers no next on the last page`() {
            // given
            accounts.anAccount(name = AccountName.of(LAST))

            // when
            val page = list(PageRequest(before(LAST), PageRequest.MAX_LIMIT, false))

            // then
            page.items.map { it.name }.last() shouldBe LAST
            page.next.shouldBeNull()
        }

        @Test
        fun `refuses a cursor from another list`() {
            // given
            val foreign = Cursor.encode("added", emptyMap(), listOf("x"), UUID.randomUUID())

            // when / then
            shouldThrow<Invalid> { list(PageRequest(foreign, 50, false)) }
        }
    }

    @Nested
    @Isolated
    inner class Total {
        @Test
        fun `answers the total only when asked`() {
            // given
            accounts.anAccount()

            // when
            val counted = list(PageRequest(null, 1, true))
            val uncounted = list(PageRequest(null, 1, false))

            // then
            counted.total shouldBe rows.idsEvery().size.toLong()
            uncounted.total.shouldBeNull()
        }
    }

    @Test
    fun `refuses a person, who isn't the admin`() {
        // given
        val person = people.anOwner(accounts.anAccount().id)

        // when / then
        shouldThrow<NotAllowed> {
            ask(ListAccounts.Query(PageRequest(null, 1, false)), by = person.actor)
        }
    }

    private fun list(request: PageRequest): Page<AdminAccountView> =
        ask(ListAccounts.Query(request), by = AdminActor)

    private fun uniquePrefix() = "Lista ${UUID.randomUUID().toString().filter(Char::isLetter)}"

    private fun before(name: String) = Cursor.encode("name", emptyMap(), listOf(name), UUID(0, 0))

    private companion object {
        const val LAST = "龘 última"
        val NAMES: Collator =
            Collator.getInstance(Locale.forLanguageTag("pt")).apply { strength = Collator.PRIMARY }
        val PORTUGUESE: Comparator<Account> =
            compareBy(NAMES) { account: Account -> account.name.value }
                .thenBy { it.id.value.toString() }
    }
}
