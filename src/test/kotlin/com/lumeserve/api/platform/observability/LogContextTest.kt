package com.lumeserve.api.platform.observability

import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.security.PersonActor
import com.lumeserve.api.platform.security.SessionId
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.module.ContextSeenCommand
import com.lumeserve.api.platform.testing.fixtures.module.TestGates
import com.lumeserve.api.platform.testing.fixtures.module.TestPermissions
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.PersonId
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldStartWith
import org.junit.jupiter.api.Test
import org.slf4j.MDC
import org.springframework.context.annotation.Import
import java.time.Clock
import java.util.UUID

@Import(TestGates::class)
class LogContextTest(
    dispatcher: Dispatcher,
    clock: Clock,
    private val gates: TestGates,
) : UseCaseTest(dispatcher, clock) {
    @Test
    fun `a use case's lines carry its use case, command id and account`() {
        // given
        val account = AccountId(UUID.randomUUID())
        val person = PersonActor(PersonId(UUID.randomUUID()), SessionId(UUID.randomUUID()))
        gates.grant(person, account, TestPermissions.WIDGETS_LOOK)

        // when
        val seen = send(ContextSeenCommand(account), by = person)

        // then
        seen["use_case"] shouldBe "account:widgets:look"
        seen["account_id"] shouldBe account.toString()
        seen.getValue("command_id") shouldStartWith "command:"
    }

    @Test
    fun `a use case's fields are gone once it ends`() {
        // given
        val account = AccountId(UUID.randomUUID())
        val person = PersonActor(PersonId(UUID.randomUUID()), SessionId(UUID.randomUUID()))
        gates.grant(person, account, TestPermissions.WIDGETS_LOOK)

        // when
        send(ContextSeenCommand(account), by = person)

        // then
        MDC.get("use_case").shouldBeNull()
        MDC.get("command_id").shouldBeNull()
        MDC.get("account_id").shouldBeNull()
    }

    @Test
    fun `a scope puts the context back as it found it, even what was put inside it`() {
        // given
        MDC.put("job", "outer")

        // when
        LogContext.with(mapOf(LogField.JOB to "inner")) {
            LogContext.put(LogField.ACTOR, PersonActor(PersonId(UUID(0, 1)), SessionId(UUID(0, 2))))
            MDC.get("actor") shouldBe "person:00000000-0000-0000-0000-000000000001"
            MDC.get("job") shouldBe "inner"
        }

        // then
        MDC.get("job") shouldBe "outer"
        MDC.get("actor").shouldBeNull()
        MDC.remove("job")
    }
}
