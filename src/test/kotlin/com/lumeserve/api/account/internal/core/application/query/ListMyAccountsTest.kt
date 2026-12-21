package com.lumeserve.api.account.internal.core.application.query

import com.lumeserve.api.account.internal.core.application.permission.AccountPermissions
import com.lumeserve.api.account.internal.core.domain.Account
import com.lumeserve.api.account.internal.core.domain.AccountName
import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.error.Unauthenticated
import com.lumeserve.api.platform.security.AnonymousActor
import com.lumeserve.api.platform.security.Permission
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.web.Cursor
import com.lumeserve.api.platform.web.PageRequest
import com.lumeserve.api.shared.Module
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import java.time.Clock
import java.util.UUID

@Import(AccountFixtures::class, IdentityFixtures::class)
class ListMyAccountsTest(
    dispatcher: Dispatcher,
    clock: Clock,
    private val accounts: AccountBuilder,
    private val people: PersonBuilder,
) : UseCaseTest(dispatcher, clock) {
    @Test
    fun `lists the person's accounts by name, each with what they may do there`() {
        // given
        val tasca =
            accounts.anAccount(
                name = AccountName.of("Tasca"),
                products = setOf(Module.MENU),
            )
        val avila = accounts.anAccount(name = AccountName.of("Ávila"))
        val bistro = accounts.anAccount(name = AccountName.of("bistrô"))
        val person = people.aPerson()
        listOf(tasca, avila, bistro).forEach { people.makeOwner(it.id, person) }

        // when
        val page = ask(ListMyAccounts.Query(firstPage()), by = person.actor)

        // then
        page.items.map { it.name } shouldContainExactly listOf("Ávila", "bistrô", "Tasca")
        page.items.first { it.id == tasca.id }.products shouldBe setOf(Module.MENU)
        page.items.forEach {
            it.permissions.map(Permission::key) shouldContainExactlyInAnyOrder
                AccountPermissions.roles.map(Permission::key) +
                listOf(
                    "identity:agents:connect",
                    "identity:agents:list",
                    "identity:agents:disconnect",
                )
        }
        page.next.shouldBeNull()
        page.total.shouldBeNull()
    }

    @Test
    fun `leaves out accounts the person doesn't belong to`() {
        // given
        val mine = accounts.anAccount()
        val person = people.anOwner(mine.id)
        val theirs = accounts.anAccount()
        people.anOwner(theirs.id)

        // when
        val page = ask(ListMyAccounts.Query(firstPage()), by = person.actor)

        // then
        page.items.map { it.id } shouldContainExactly listOf(mine.id)
    }

    @Test
    fun `answers an empty page for a person with no accounts`() {
        // given
        val person = people.aPerson()

        // when
        val page = ask(ListMyAccounts.Query(firstPage()), by = person.actor)

        // then
        page.items.shouldBeEmpty()
        page.next.shouldBeNull()
    }

    @Test
    fun `pages through the accounts with the cursor, same names ordered by id`() {
        // given
        val person = people.aPerson()
        val names = listOf("Adega", "Casa", "Casa", "casa", "Doca")
        val made = names.map { accounts.anAccount(name = AccountName.of(it)) }
        made.forEach { people.makeOwner(it.id, person) }
        val expected =
            made.sortedWith(
                compareBy<Account> {
                    it.name.value.lowercase()
                }.thenBy { it.id.value.toString() },
            )

        // when
        val first = ask(ListMyAccounts.Query(PageRequest(null, 2, false)), by = person.actor)
        val second = ask(ListMyAccounts.Query(PageRequest(first.next, 2, false)), by = person.actor)
        val third = ask(ListMyAccounts.Query(PageRequest(second.next, 2, false)), by = person.actor)

        // then
        first.next.shouldNotBeNull()
        second.next.shouldNotBeNull()
        third.next.shouldBeNull()
        (first.items + second.items + third.items).map { it.id } shouldContainExactly
            expected.map { it.id }
    }

    @Test
    fun `refuses a cursor from another list`() {
        // given
        val person = people.aPerson()
        val foreign = Cursor.encode("added", emptyMap(), listOf("x"), UUID.randomUUID())

        // when / then
        shouldThrow<Invalid> {
            ask(ListMyAccounts.Query(PageRequest(foreign, 50, false)), by = person.actor)
        }
    }

    @Test
    fun `refuses the anonymous actor`() {
        // when / then
        shouldThrow<Unauthenticated> { ask(ListMyAccounts.Query(firstPage()), by = AnonymousActor) }
    }

    private fun firstPage() = PageRequest.of(after = null, limit = null)
}
