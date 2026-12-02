package com.lumeserve.api.platform.security

import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Module
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Test
import java.time.Clock
import java.util.UUID

class DefaultGatesTest(
    dispatcher: Dispatcher,
    clock: Clock,
    private val productGate: ProductGate,
) : UseCaseTest(dispatcher, clock) {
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
