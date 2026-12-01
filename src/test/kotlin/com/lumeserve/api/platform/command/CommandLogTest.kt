package com.lumeserve.api.platform.command

import com.lumeserve.api.platform.error.Conflict
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.security.PersonActor
import com.lumeserve.api.platform.security.SessionId
import com.lumeserve.api.platform.security.SystemActor
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.testing.fixtures.attempt
import com.lumeserve.api.platform.testing.fixtures.module.CountedCommand
import com.lumeserve.api.platform.testing.fixtures.module.CountedOutsideCommand
import com.lumeserve.api.platform.testing.fixtures.module.Recorder
import com.lumeserve.api.platform.testing.fixtures.module.TestGates
import com.lumeserve.api.platform.testing.fixtures.module.TestPermissions
import com.lumeserve.api.platform.testing.fixtures.refusalCode
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.PersonId
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import java.time.Clock
import java.time.Duration
import java.time.temporal.ChronoUnit
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors

@Import(TestGates::class, CommandRows::class)
class CommandLogTest(
    dispatcher: Dispatcher,
    private val clock: Clock,
    private val gates: TestGates,
    private val recorder: Recorder,
    private val rows: CommandRows,
    private val log: CommandLog,
) : UseCaseTest(dispatcher, clock) {
    @Test
    fun `a command id sent twice is carried out once, and the second answer is the first's`() {
        // given
        val (account, person) = anAllowedPerson()
        val command = CountedCommand(account, aName())
        val id = CommandId.new(clock)
        val first = send(command, by = person, commandId = id)

        // when
        val second = send(command, by = person, commandId = id)

        // then
        second shouldBe first
        recorder.runsOf(command.name) shouldBe 1
    }

    @Test
    fun `a command that wrote nothing still answers its retry with its result`() {
        // given
        val (account, person) = anAllowedPerson()
        val command = CountedCommand(account, aName(), writes = false)
        val id = CommandId.new(clock)
        val first = send(command, by = person, commandId = id)

        // when
        val second = send(command, by = person, commandId = id)

        // then
        second shouldBe first
        recorder.runsOf(command.name) shouldBe 1
        rows.logged(account, id).shouldBeNull()
    }

    @Test
    fun `a retry while the first run is still going is answered command in progress`() {
        // given
        val (account, person) = anAllowedPerson()
        val command = CountedCommand(account, aName())
        val id = CommandId.new(clock)
        rows.claimRunning(account, id, "account:widgets:count", command)

        // when
        val result = attempt { send(command, by = person, commandId = id) }

        // then
        refusalCode(result) shouldBe "command.in_progress"
        (result.exceptionOrNull() as Conflict).retryAfter shouldBe Duration.ofSeconds(1)
    }

    @Test
    fun `a retry after the write but before the result is stored is answered already done`() {
        // given
        val (account, person) = anAllowedPerson()
        val command = CountedCommand(account, aName())
        val id = CommandId.new(clock)
        send(command, by = person, commandId = id)
        rows.setState(id, "written")

        // when
        val result = attempt { send(command, by = person, commandId = id) }

        // then
        refusalCode(result) shouldBe "command.already_done"
    }

    @Test
    fun `a retry of a logged command whose claim was cleared is answered already done`() {
        // given
        val (account, person) = anAllowedPerson()
        val command = CountedCommand(account, aName())
        val id = CommandId.new(clock)
        send(command, by = person, commandId = id)
        rows.forget(id)

        // when
        val result = attempt { send(command, by = person, commandId = id) }

        // then
        refusalCode(result) shouldBe "command.already_done"
        recorder.runsOf(command.name) shouldBe 1
    }

    @Test
    fun `the same id with a different command is refused as reused`() {
        // given
        val (account, person) = anAllowedPerson()
        val id = CommandId.new(clock)
        send(CountedCommand(account, aName()), by = person, commandId = id)

        // when
        val result = attempt { send(CountedCommand(account, aName()), by = person, commandId = id) }

        // then
        refusalCode(result) shouldBe "command.id_reused"
    }

    @Test
    fun `the same id in another account is refused as reused`() {
        // given
        val (account, person) = anAllowedPerson()
        val other = anAccount()
        gates.grant(person, other, TestPermissions.WIDGETS_COUNT)
        val name = aName()
        val id = CommandId.new(clock)
        send(CountedCommand(account, name), by = person, commandId = id)

        // when
        val result = attempt { send(CountedCommand(other, name), by = person, commandId = id) }

        // then
        refusalCode(result) shouldBe "command.id_reused"
    }

    @Test
    fun `a failed command releases its claim, so a retry runs it again`() {
        // given
        val (account, person) = anAllowedPerson()
        val command = CountedCommand(account, aName(), refuses = true)
        val id = CommandId.new(clock)
        attempt { send(command, by = person, commandId = id) }

        // when
        val retried = attempt { send(command, by = person, commandId = id) }

        // then
        refusalCode(retried) shouldBe "fixture.widget.refused"
        recorder.runsOf(command.name) shouldBe 2
    }

    @Test
    fun `a command whose writing transaction rolls back leaves no log entry`() {
        // given
        val (account, person) = anAllowedPerson()
        val id = CommandId.new(clock)

        // when
        attempt {
            send(
                CountedCommand(account, aName(), refuses = true),
                by = person,
                commandId = id,
            )
        }

        // then
        rows.logged(account, id).shouldBeNull()
        rows.stateOf(id).shouldBeNull()
    }

    @Test
    fun `a claim left running for over a minute is taken over by a retry`() {
        // given
        val (account, person) = anAllowedPerson()
        val command = CountedCommand(account, aName())
        val id = CommandId.new(clock)
        rows.claimRunning(account, id, "account:widgets:count", command)
        rows.backdate(id, Duration.ofMinutes(2))

        // when
        send(command, by = person, commandId = id)

        // then
        recorder.runsOf(command.name) shouldBe 1
        rows.stateOf(id) shouldBe "done"
    }

    @Test
    fun `two racing retries of a stale claim can't both take it over`() {
        // given
        val account = anAccount()
        val id = CommandId.new(clock)
        val hash = ByteArray(1)
        log.claim(account, id, hash)
        rows.backdate(id, Duration.ofMinutes(2))
        val start = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(RACERS)

        // when
        val claims =
            pool.use { racing ->
                List(RACERS) {
                    racing.submit(
                        Callable {
                            start.await()
                            log.claim(account, id, hash)
                        },
                    )
                }.also { start.countDown() }
                    .map { it.get() }
            }

        // then
        claims.count { it is Claim.New } shouldBe 1
    }

    @Test
    fun `a run whose claim was taken over can neither release nor finish it`() {
        // given
        val account = anAccount()
        val id = CommandId.new(clock)
        val stale = log.claim(account, id, ByteArray(1)) as Claim.New
        rows.backdate(id, Duration.ofMinutes(2))
        log.claim(account, id, ByteArray(1)) as Claim.New

        // when
        log.release(id, stale.run)
        log.finish(id, stale.run, "{}")

        // then
        rows.stateOf(id) shouldBe "running"
    }

    @Test
    fun `a request's command without an idempotency key is refused as missing`() {
        // given
        val (account, person) = anAllowedPerson()

        // when
        val result =
            attempt { send(CountedCommand(account, aName()), by = person, commandId = null) }

        // then
        refusalCode(result) shouldBe "request.idempotency_key.missing"
    }

    @Test
    fun `System's command without an id is claimed under one the dispatcher makes`() {
        // given
        val account = anAccount()
        gates.grant(SystemActor, account, TestPermissions.WIDGETS_COUNT)

        // when
        val counted = send(CountedCommand(account, aName()), by = SystemActor, commandId = null)

        // then
        val id = CommandId(UUID.fromString(counted.commandIdSeen))
        rows.logged(account, id)?.actorKind shouldBe "system"
        rows.stateOf(id) shouldBe "done"
    }

    @Test
    fun `a command that doesn't name its account runs again on a retry`() {
        // given
        val person = aPerson()
        gates.grant(person, null, TestPermissions.WIDGETS_COUNT_OUTSIDE)
        val command = CountedOutsideCommand(aName())
        val id = CommandId.new(clock)
        send(command, by = person, commandId = id)

        // when
        val second = send(command, by = person, commandId = id)

        // then
        second shouldBe 2
    }

    @Test
    fun `the writing transaction logs the command's name, actor and moment`() {
        // given
        val (account, person) = anAllowedPerson()
        val id = CommandId.new(clock)
        val occurredAt = clock.instant().minus(Duration.ofHours(2)).truncatedTo(ChronoUnit.MICROS)

        // when
        val counted = send(CountedCommand(account, aName()), by = person, occurredAt, id)

        // then
        counted.commandIdSeen shouldBe id.value.toString()
        rows.logged(account, id) shouldBe
            CommandRows.Logged(
                "account:widgets:count",
                "person",
                person.person.value,
                occurredAt,
                clock.instant().truncatedTo(ChronoUnit.MICROS),
            )
        rows.stateOf(id) shouldBe "done"
    }

    @Test
    fun `a listener's command is logged under the actor who caused its event`() {
        // given
        val account = anAccount()
        val person = aPerson()
        gates.grant(SystemActor, account, TestPermissions.WIDGETS_COUNT)
        val id = CommandId.new(clock)

        // when
        CurrentCall(SystemActor, id, clock.instant(), causedBy = person).around {
            dispatcher.send(CountedCommand(account, aName()))
        }

        // then
        rows.logged(account, id)?.actorKind shouldBe "person"
        rows.logged(account, id)?.person shouldBe person.person.value
    }

    @Test
    fun `a command's log entry is seen only in its own account`() {
        // given
        val (account, person) = anAllowedPerson()
        val id = CommandId.new(clock)
        send(CountedCommand(account, aName()), by = person, commandId = id)

        // when
        val elsewhere = rows.logged(anAccount(), id)

        // then
        elsewhere.shouldBeNull()
        rows.logged(account, id).shouldNotBeNull()
    }

    private fun anAllowedPerson(): Pair<AccountId, PersonActor> {
        val account = anAccount()
        val person = aPerson()
        gates.grant(person, account, TestPermissions.WIDGETS_COUNT)
        return account to person
    }

    private fun anAccount() = AccountId(UUID.randomUUID())

    private fun aPerson() = PersonActor(PersonId(UUID.randomUUID()), SessionId(UUID.randomUUID()))

    private fun aName() = "widget-${UUID.randomUUID()}"

    private companion object {
        const val RACERS = 4
    }
}
