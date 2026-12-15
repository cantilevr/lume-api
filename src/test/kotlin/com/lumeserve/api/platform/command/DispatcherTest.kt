package com.lumeserve.api.platform.command

import com.lumeserve.api.platform.error.Unauthenticated
import com.lumeserve.api.platform.security.AnonymousActor
import com.lumeserve.api.platform.security.PersonActor
import com.lumeserve.api.platform.security.SessionId
import com.lumeserve.api.platform.security.SystemActor
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.attempt
import com.lumeserve.api.platform.testing.fixtures.module.TestCommand
import com.lumeserve.api.platform.testing.fixtures.module.TestGates
import com.lumeserve.api.platform.testing.fixtures.module.TestOutsideCommand
import com.lumeserve.api.platform.testing.fixtures.module.TestPermissions
import com.lumeserve.api.platform.testing.fixtures.module.TestProductCommand
import com.lumeserve.api.platform.testing.fixtures.module.TestProductQuery
import com.lumeserve.api.platform.testing.fixtures.module.TestPublicProductQuery
import com.lumeserve.api.platform.testing.fixtures.module.TestQuery
import com.lumeserve.api.platform.testing.fixtures.refusalCode
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Module
import com.lumeserve.api.shared.PersonId
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import java.time.Clock
import java.util.UUID

@Import(TestGates::class)
class DispatcherTest(
    dispatcher: Dispatcher,
    clock: Clock,
    private val gates: TestGates,
) : UseCaseTest(dispatcher, clock) {
    @Test
    fun `a command runs when the actor holds its permission in its account`() {
        // given
        val account = anAccount()
        val person = aPerson()
        gates.grant(person, account, TestPermissions.WIDGETS_ADD)

        // when
        val call = send(TestCommand(account), by = person)

        // then
        call.actor shouldBe person
    }

    @Test
    fun `a command is refused with access denied when the actor doesn't hold its permission`() {
        // given
        val account = anAccount()
        val person = aPerson()
        gates.grant(person, account, TestPermissions.WIDGETS_READ)

        // when
        val result = attempt { send(TestCommand(account), by = person) }

        // then
        refusalCode(result) shouldBe "access.denied"
    }

    @Test
    fun `the anonymous actor without the permission is refused as needing credentials`() {
        // given
        val account = anAccount()

        // when
        val result = attempt { send(TestCommand(account), by = AnonymousActor) }

        // then
        result.exceptionOrNull().shouldBeInstanceOf<Unauthenticated>()
        refusalCode(result) shouldBe "auth.required"
    }

    @Test
    fun `a permission held in one account doesn't reach another`() {
        // given
        val person = aPerson()
        gates.grant(person, anAccount(), TestPermissions.WIDGETS_ADD)

        // when
        val result = attempt { send(TestCommand(anAccount()), by = person) }

        // then
        refusalCode(result) shouldBe "access.denied"
    }

    @Test
    fun `a query is checked like a command`() {
        // given
        val account = anAccount()
        val person = aPerson()
        gates.grant(person, account, TestPermissions.WIDGETS_ADD)

        // when
        val refused = attempt { ask(TestQuery(account), by = person) }
        gates.grant(person, account, TestPermissions.WIDGETS_READ)
        val call = ask(TestQuery(account), by = person)

        // then
        refusalCode(refused) shouldBe "access.denied"
        call.actor shouldBe person
    }

    @Test
    fun `a command outside any account is checked with no account`() {
        // given
        val person = aPerson()
        gates.grant(person, null, TestPermissions.WIDGETS_COUNT_ALL)

        // when
        val call = send(TestOutsideCommand, by = person)

        // then
        call.actor shouldBe person
    }

    @Test
    fun `a product's use case is refused with product off when the account doesn't have it`() {
        // given
        val account = anAccount()
        val person = aPerson()
        gates.grant(person, account, TestPermissions.WINES_ADD)

        // when
        val result = attempt { send(TestProductCommand(account), by = person) }

        // then
        refusalCode(result) shouldBe "product.off"
    }

    @Test
    fun `System's product use case outside a job is still refused with product off`() {
        // given
        val account = anAccount()
        gates.grant(SystemActor, account, TestPermissions.WINES_ADD)

        // when
        val result = attempt { send(TestProductCommand(account), by = SystemActor) }

        // then
        refusalCode(result) shouldBe "product.off"
    }

    @Test
    fun `a product's use case runs when the account has it on`() {
        // given
        val account = anAccount()
        val person = aPerson()
        gates.grant(person, account, TestPermissions.WINES_ADD)
        gates.turnOn(account, Module.CELLAR)

        // when
        val call = send(TestProductCommand(account), by = person)

        // then
        call.actor shouldBe person
    }

    @Test
    fun `a product's query that names an account is refused with product off when it's off`() {
        // given
        val account = anAccount()
        val person = aPerson()
        gates.grant(person, account, TestPermissions.WINES_READ)

        // when
        val result = attempt { ask(TestProductQuery(account), by = person) }

        // then
        refusalCode(result) shouldBe "product.off"
    }

    @Test
    fun `a product's query that names no account reaches its use case with no product check`() {
        // given
        gates.grant(AnonymousActor, null, TestPermissions.WINES_READ)

        // when
        val call = ask(TestPublicProductQuery, by = AnonymousActor)

        // then
        call.actor shouldBe AnonymousActor
    }

    @Test
    fun `the permission is checked before the product`() {
        // given
        val account = anAccount()
        gates.turnOn(account, Module.CELLAR)

        // when
        val result = attempt { send(TestProductCommand(account), by = aPerson()) }

        // then
        refusalCode(result) shouldBe "access.denied"
    }

    private fun anAccount() = AccountId(UUID.randomUUID())

    private fun aPerson() = PersonActor(PersonId(UUID.randomUUID()), SessionId(UUID.randomUUID()))
}
