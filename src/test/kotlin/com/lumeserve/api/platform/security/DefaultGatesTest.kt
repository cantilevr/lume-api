package com.lumeserve.api.platform.security

import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.attempt
import com.lumeserve.api.platform.testing.fixtures.module.TestCommand
import com.lumeserve.api.platform.testing.fixtures.module.TestOutsideCommand
import com.lumeserve.api.platform.testing.fixtures.refusalCode
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Module
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import java.time.Clock
import java.util.UUID

class DefaultGatesTest(
    dispatcher: Dispatcher,
    clock: Clock,
    private val permissionGate: PermissionGate,
    private val productGate: ProductGate,
) : UseCaseTest(dispatcher, clock) {
    @ParameterizedTest(name = "{0}")
    @MethodSource("com.lumeserve.api.platform.security.Actors#all")
    fun `until identity provides the gate, every use case is refused with access denied`(
        actor: Actor,
    ) {
        // given
        val account = AccountId(UUID.randomUUID())

        // when
        val inAccount = attempt { send(TestCommand(account), by = actor) }
        val outside = attempt { send(TestOutsideCommand, by = actor) }

        // then
        permissionGate.shouldBeInstanceOf<DenyingPermissionGate>()
        refusalCode(inAccount) shouldBe "access.denied"
        refusalCode(outside) shouldBe "access.denied"
        permissionGate.granted(actor, account).shouldBeEmpty()
    }

    @Test
    fun `until account provides the gate, no account has any product`() {
        // given
        val account = AccountId(UUID.randomUUID())

        // when
        val products = Module.entries.filter { productGate.hasProduct(account, it) }

        // then
        productGate.shouldBeInstanceOf<NoProductGate>()
        products.shouldBeEmpty()
    }
}
