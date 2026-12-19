package com.lumeserve.api.platform.event

import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.security.SystemActor
import com.lumeserve.api.platform.security.anAgent
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.testing.fixtures.EventBench
import com.lumeserve.api.platform.testing.fixtures.LogLines
import com.lumeserve.api.platform.testing.fixtures.module.EventPermissions
import com.lumeserve.api.platform.testing.fixtures.module.PublishWidgetCommand
import com.lumeserve.api.platform.testing.fixtures.module.TestGates
import com.lumeserve.api.platform.testing.fixtures.module.WidgetAdded
import com.lumeserve.api.platform.testing.fixtures.module.WidgetListener
import com.lumeserve.api.platform.testing.fixtures.text
import com.lumeserve.api.shared.AccountId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.context.annotation.Import
import tools.jackson.databind.json.JsonMapper
import java.time.Clock

@ExtendWith(OutputCaptureExtension::class)
@Import(EventTests::class)
@Isolated
class EventsTest(
    dispatcher: Dispatcher,
    private val clock: Clock,
    private val gates: TestGates,
    private val bench: EventBench,
    private val commands: CommandRows,
    private val json: JsonMapper,
) : UseCaseTest(dispatcher, clock) {
    private val person = aPerson()
    private val account = gates.anAccountWithListeners(person)

    @Test
    fun `a listener gets an event after its publisher commits, sees its writes, as System`() {
        // given
        val name = aWidgetName()
        val command = CommandId.new(clock)

        // when
        val header = send(PublishWidgetCommand(account, name), by = person, commandId = command)

        // then
        eventually { bench.hearings.heard[name].shouldNotBeNull() }
        val hearing = bench.hearings.heard.getValue(name)
        hearing.widgetsSeen shouldBe 1
        val call = hearing.call
        call.actor shouldBe SystemActor
        call.causedBy shouldBe person
        call.causedByCommand shouldBe command
        call.commandId shouldBe Listening.commandIdFor(header.eventId, WidgetListener.NAME)
        call.occurredAt shouldBe header.occurredAt
        val logged = commands.logged(account, checkNotNull(call.commandId)).shouldNotBeNull()
        logged.causedBy shouldBe command.value
        logged.person shouldBe person.person.value
        eventually { bench.statusOf(header) shouldBe "COMPLETED" }
    }

    @Test
    fun `the header names the account, the command and the actor that published it`() {
        // given
        val command = CommandId.new(clock)

        // when
        val header =
            send(PublishWidgetCommand(account, aWidgetName()), by = person, commandId = command)

        // then
        header.accountId shouldBe account
        header.commandId shouldBe command
        header.actor shouldBe person
    }

    @Test
    fun `an agent is written into the header as kind agent, and read back the same`() {
        // given
        val agent = anAgent(account)
        gates.grant(agent, account, EventPermissions.WIDGETS_PUBLISH)
        val name = aWidgetName()

        // when
        val header = send(PublishWidgetCommand(account, name), by = agent)

        // then
        eventually { bench.hearings.heard[name].shouldNotBeNull() }
        val call =
            bench.hearings.heard
                .getValue(name)
                .call
        call.causedBy shouldBe agent
        val stored =
            bench.rows
                .of(header.eventId)
                .first()
                .json
        json.readTree(stored)["header"]["actor"] shouldBe
            json.readTree(
                """
                {"kind": "agent", "person": "${agent.person.value}",
                 "account": "${agent.account.value}",
                 "connection": "${agent.connection.value}", "client": "${agent.client.value}"}
                """,
            )
        val logged = commands.logged(account, checkNotNull(call.commandId)).shouldNotBeNull()
        logged.actorKind shouldBe "agent"
        logged.person shouldBe agent.person.value
        logged.connection shouldBe agent.connection.value
        eventually { bench.statusOf(header) shouldBe "COMPLETED" }
    }

    @Test
    fun `a listener never gets an event whose publisher rolled back`() {
        // given
        val rolledBack = aWidgetName()
        val committed = aWidgetName()

        // when
        shouldThrow<IllegalStateException> {
            send(PublishWidgetCommand(account, rolledBack, rollsBack = true), by = person)
        }
        send(PublishWidgetCommand(account, committed), by = person)

        // then
        eventually { bench.hearings.heard[committed].shouldNotBeNull() }
        bench.hearings.deliveriesOf(rolledBack) shouldBe 0
        bench.rows.withName(rolledBack).shouldBeEmpty()
    }

    @Test
    fun `publishing outside a transaction fails loudly`() {
        // given
        val header = aHeader(account)

        // when
        val failure = shouldThrow<IllegalStateException> { bench.publisher.publishOutside(header) }

        // then
        failure.message shouldBe
            "WidgetAdded was published outside a transaction, so no listener would get it"
    }

    @Test
    fun `an account event without an account fails when it's made`() {
        // given
        val header = aHeader(account = null)

        // when
        val failure = shouldThrow<IllegalStateException> { WidgetAdded(header, aWidgetName()) }

        // then
        failure.message shouldBe "WidgetAdded happens in an account, but its header has none"
    }

    @Test
    fun `an event delivered twice runs its listener's command once`() {
        // given
        val name = aWidgetName()
        val header = send(PublishWidgetCommand(account, name), by = person)
        eventually { bench.statusOf(header) shouldBe "COMPLETED" }

        // when
        bench.listener.on(WidgetAdded(header, name))

        // then
        eventually { bench.hearings.deliveriesOf(name) shouldBe 2 }
        bench.hearings.runsOf(name) shouldBe 1
    }

    @Test
    fun `a refused command counts as delivered, and its first refusal is a warning`(
        output: CapturedOutput,
    ) {
        // given
        val name = aWidgetName()
        bench.hearings.refusing[name] = "fixture.widget.refused"

        // when
        val header = send(PublishWidgetCommand(account, name), by = person)

        // then
        eventually { bench.statusOf(header) shouldBe "COMPLETED" }
        val line = LogLines.from(output, Listening::class.java.name).single { it.isFor(header) }
        line.text("level") shouldBe "WARN"
        line.text("outcome") shouldBe "skipped"
        line.text("code") shouldBe "fixture.widget.refused"
        line.text("attempt") shouldBe "1"
    }

    @Test
    fun `a listener's command for a product that's off runs nothing, and is written as INFO`(
        output: CapturedOutput,
    ) {
        // given
        val name = aWidgetName()
        bench.hearings.inCellar += name
        gates.grant(SystemActor, account, EventPermissions.WIDGETS_HEAR_IN_CELLAR)

        // when
        val header = send(PublishWidgetCommand(account, name), by = person)

        // then
        eventually { bench.statusOf(header) shouldBe "COMPLETED" }
        bench.hearings.runsOf(name) shouldBe 0
        val line = LogLines.from(output, Listening::class.java.name).single { it.isFor(header) }
        line.text("level") shouldBe "INFO"
        line.text("outcome") shouldBe "skipped"
        line.text("code") shouldBe "product.off"
        line.text("attempt") shouldBe "1"
    }

    private fun aHeader(account: AccountId?) =
        EventHeader(
            EventId.new(clock),
            SystemActor,
            clock.instant(),
            account,
            CommandId.new(clock),
            traceparent = null,
        )
}
