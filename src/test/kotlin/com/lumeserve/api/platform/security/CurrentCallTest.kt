package com.lumeserve.api.platform.security

import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.module.TestCommand
import com.lumeserve.api.platform.testing.fixtures.module.TestGates
import com.lumeserve.api.platform.testing.fixtures.module.TestPermissions
import com.lumeserve.api.shared.AccountId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import org.springframework.context.annotation.Import
import java.time.Clock
import java.time.Instant
import java.util.UUID

@Import(TestGates::class)
class CurrentCallTest(
    dispatcher: Dispatcher,
    clock: Clock,
    private val gates: TestGates,
) : UseCaseTest(dispatcher, clock) {
    @ParameterizedTest(name = "{0}")
    @MethodSource("com.lumeserve.api.platform.security.Actors#all")
    fun `the use case sees the actor and the moment it was sent with`(actor: Actor) {
        // given
        val account = AccountId(UUID.randomUUID())
        val moment = Instant.parse("2026-11-28T20:14:00Z")
        gates.grant(actor, account, TestPermissions.WIDGETS_ADD)

        // when
        val call = send(TestCommand(account), by = actor, occurredAt = moment)

        // then
        call.actor shouldBe actor
        call.occurredAt shouldBe moment
    }

    @Test
    fun `the current call can't be read outside a call`() {
        // given no call bound

        // when
        val refused = shouldThrow<IllegalStateException> { CurrentCall.get() }

        // then
        refused.message shouldContain "No call is bound"
    }
}
