package com.lumeserve.api.platform.command

import com.lumeserve.api.platform.error.Refused
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.security.PersonActor
import com.lumeserve.api.platform.security.SessionId
import com.lumeserve.api.platform.security.SystemActor
import com.lumeserve.api.platform.security.anAgent
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.testing.fixtures.attempt
import com.lumeserve.api.platform.testing.fixtures.module.CountedCommand
import com.lumeserve.api.platform.testing.fixtures.module.CountedOutsideCommand
import com.lumeserve.api.platform.testing.fixtures.module.Recorder
import com.lumeserve.api.platform.testing.fixtures.module.Recorder.Ending
import com.lumeserve.api.platform.testing.fixtures.module.TestGates
import com.lumeserve.api.platform.testing.fixtures.module.TestPermissions
import com.lumeserve.api.platform.testing.fixtures.refusalCode
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.PersonId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import java.time.Clock
import java.time.Duration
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
        recorder.widgets(account, command.name) shouldBe 1
    }

    @Test
    fun `a claimed command that writes nothing is logged, and its retry answered from the log`() {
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
        rows.logged(account, id)?.state shouldBe "done"
    }

    @Test
    fun `the row records the command's name, actor and moment, and its id is the transaction's`() {
        // given
        val (account, person) = anAllowedPerson()
        val id = CommandId.new(clock)
        val occurredAt = clock.instant().minus(Duration.ofHours(2))

        // when
        val counted = send(CountedCommand(account, aName()), by = person, occurredAt, id)

        // then
        counted.commandIdSeen shouldBe id.value.toString()
        rows.logged(account, id) shouldBe
            CommandRows.Logged(
                name = "account:widgets:count",
                actorKind = "person",
                person = person.person.value,
                occurredAt = occurredAt,
                receivedAt = clock.instant(),
                state = "done",
                claimed = true,
                causedBy = null,
                connection = null,
            )
    }

    @Test
    fun `an agent's command is logged as kind agent, with its person and its connection`() {
        // given
        val account = anAccount()
        val agent = anAgent(account)
        gates.grant(agent, account, TestPermissions.WIDGETS_COUNT)
        val id = CommandId.new(clock)

        // when
        send(CountedCommand(account, aName()), by = agent, commandId = id)

        // then
        val logged = rows.logged(account, id).shouldNotBeNull()
        logged.actorKind shouldBe "agent"
        logged.person shouldBe agent.person.value
        logged.connection shouldBe agent.connection.value
    }

    @Test
    fun `a retry while the first run is still going is answered command in progress`() {
        // given
        val (account, person) = anAllowedPerson()
        val command = CountedCommand(account, aName(), ending = Ending.FAILS)
        val id = CommandId.new(clock)
        runCatching { send(command, by = person, commandId = id) }

        // when
        val result = attempt { send(command, by = person, commandId = id) }

        // then
        refusalCode(result) shouldBe "command.in_progress"
    }

    @Test
    fun `a failure leaves the row running, its write rolled back, for a retry to take over`() {
        // given
        val (account, person) = anAllowedPerson()
        val name = aName()
        val id = CommandId.new(clock)
        val failing = CountedCommand(account, name, ending = Ending.FAILS)
        runCatching { send(failing, by = person, commandId = id) }
        rows.logged(account, id)?.state shouldBe "running"
        recorder.widgets(account, name) shouldBe 0
        rows.backdateClaim(account, id, Duration.ofMinutes(2))

        // when
        val retried = runCatching { send(failing, by = person, commandId = id) }

        // then
        retried.exceptionOrNull().shouldBeInstanceOf<IllegalStateException>()
        recorder.runsOf(name) shouldBe 2
    }

    @Test
    fun `a row left running for over a minute is taken over by a retry, which finishes it`() {
        // given
        val (account, person) = anAllowedPerson()
        val command = CountedCommand(account, aName())
        val id = CommandId.new(clock)
        rows.claimRunning(account, entry(id), command)
        rows.backdateClaim(account, id, Duration.ofMinutes(2))

        // when
        send(command, by = person, commandId = id)

        // then
        recorder.runsOf(command.name) shouldBe 1
        rows.logged(account, id)?.state shouldBe "done"
    }

    @Test
    fun `a refusal is stored, and a retry gets the same refusal without running again`() {
        // given
        val (account, person) = anAllowedPerson()
        val command = CountedCommand(account, aName(), ending = Ending.REFUSES)
        val id = CommandId.new(clock)
        val first = attempt { send(command, by = person, commandId = id) }

        // when
        val second = attempt { send(command, by = person, commandId = id) }

        // then
        refusalCode(second) shouldBe "fixture.widget.refused"
        val firstParams = (first.exceptionOrNull() as Refused).params
        (second.exceptionOrNull() as Refused).params shouldBe firstParams
        recorder.runsOf(command.name) shouldBe 1
        recorder.widgets(account, command.name) shouldBe 0
        rows.logged(account, id)?.state shouldBe "done"
    }

    @Test
    fun `a try later is not stored, so the row stays running`() {
        // given
        val (account, person) = anAllowedPerson()
        val id = CommandId.new(clock)

        // when
        val busy = CountedCommand(account, aName(), ending = Ending.TRIES_LATER)
        val result = attempt { send(busy, by = person, commandId = id) }

        // then
        refusalCode(result) shouldBe "fixture.widget.busy"
        rows.logged(account, id)?.state shouldBe "running"
    }

    @Test
    fun `an unavailable is not stored, and releases the claim, so a retry runs again at once`() {
        // given
        val (account, person) = anAllowedPerson()
        val id = CommandId.new(clock)
        val command = CountedCommand(account, aName(), ending = Ending.UNAVAILABLE)

        // when
        val first = attempt { send(command, by = person, commandId = id) }
        val released = rows.logged(account, id)
        val retry = attempt { send(command, by = person, commandId = id) }

        // then
        refusalCode(first) shouldBe "server.unavailable"
        released.shouldBeNull()
        refusalCode(retry) shouldBe "server.unavailable"
        recorder.runsOf(command.name) shouldBe 2
        recorder.widgets(account, command.name) shouldBe 0
    }

    @Test
    fun `release leaves a row that was written, or taken over by another run`() {
        // given
        val (account, _) = anAllowedPerson()
        val written = CommandId.new(clock)
        val takenOver = CommandId.new(clock)
        val command = CountedCommand(account, aName())
        val writtenRun = (rows.claimRunning(account, entry(written), command) as Claim.New).run
        rows.claimRunning(account, entry(takenOver), command)
        rows.setState(account, written, "written")

        // when
        log.release(account, written, writtenRun)
        log.release(account, takenOver, RunId.new())

        // then
        rows.logged(account, written)?.state shouldBe "written"
        rows.logged(account, takenOver)?.state shouldBe "running"
    }

    @Test
    fun `a retry after the write but before the answer is stored is answered already done`() {
        // given
        val (account, person) = anAllowedPerson()
        val command = CountedCommand(account, aName())
        val id = CommandId.new(clock)
        send(command, by = person, commandId = id)
        rows.setState(account, id, "written")

        // when
        val result = attempt { send(command, by = person, commandId = id) }

        // then
        refusalCode(result) shouldBe "command.already_done"
        recorder.runsOf(command.name) shouldBe 1
    }

    @Test
    fun `a stored result that no longer reads as the result type is answered already done`() {
        // given
        val (account, person) = anAllowedPerson()
        val command = CountedCommand(account, aName())
        val id = CommandId.new(clock)
        send(command, by = person, commandId = id)
        rows.setAnswer(account, id, """{"result": "not a Counted"}""")

        // when
        val result = attempt { send(command, by = person, commandId = id) }

        // then
        refusalCode(result) shouldBe "command.already_done"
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
    fun `the same id in another account is refused as reused, before anything runs`() {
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
        recorder.runsOf(name) shouldBe 1
        rows.logged(other, id).shouldBeNull()
    }

    @Test
    fun `a second writing transaction in one command fails, and its retry is already done`() {
        // given
        val (account, person) = anAllowedPerson()
        val command = CountedCommand(account, aName(), writesTwice = true)
        val id = CommandId.new(clock)

        // when
        val first = runCatching { send(command, by = person, commandId = id) }

        // then
        first.exceptionOrNull().shouldBeInstanceOf<IllegalStateException>()
        recorder.widgets(account, command.name) shouldBe 1
        val retry = attempt { send(command, by = person, commandId = id) }
        refusalCode(retry) shouldBe "command.already_done"
    }

    @Test
    fun `a read-only transaction before the write isn't the command's writing transaction`() {
        // given
        val (account, person) = anAllowedPerson()
        val id = CommandId.new(clock)

        // when
        val reading = CountedCommand(account, aName(), readsFirst = true)
        val counted = send(reading, by = person, commandId = id)

        // then
        counted.commandIdSeen shouldBe id.value.toString()
        rows.logged(account, id)?.state shouldBe "done"
    }

    @Test
    fun `two first sends racing on one id can't both claim it`() {
        // given
        val account = anAccount()
        val id = CommandId.new(clock)

        // when
        val claims = race { log.claim(account, entry(id), ByteArray(1)) }

        // then
        claims.count { it is Claim.New } shouldBe 1
    }

    @Test
    fun `two racing retries of a stale row can't both take it over`() {
        // given
        val account = anAccount()
        val id = CommandId.new(clock)
        log.claim(account, entry(id), ByteArray(1))
        rows.backdateClaim(account, id, Duration.ofMinutes(2))

        // when
        val claims = race { log.claim(account, entry(id), ByteArray(1)) }

        // then
        claims.count { it is Claim.New } shouldBe 1
    }

    @Test
    fun `a run that was taken over can neither mark the row written nor finish it`() {
        // given
        val account = anAccount()
        val id = CommandId.new(clock)
        val stale = log.claim(account, entry(id), ByteArray(1)) as Claim.New
        rows.backdateClaim(account, id, Duration.ofMinutes(2))
        log.claim(account, entry(id), ByteArray(1)) as Claim.New
        val name = aName()

        // when
        val marking =
            runCatching { recorderWriteAs(RunningCommand(entry(id), stale.run), account, name) }
        val finishing = runCatching { log.finish(account, id, stale.run, """{"result": null}""") }

        // then
        marking.exceptionOrNull().shouldBeInstanceOf<IllegalStateException>()
        recorder.widgets(account, name) shouldBe 0
        finishing.exceptionOrNull().shouldBeInstanceOf<IllegalStateException>()
        rows.logged(account, id)?.state shouldBe "running"
    }

    @Test
    fun `a transaction that joins the writing one doesn't count as a second writing transaction`() {
        // given
        val account = anAccount()
        val id = CommandId.new(clock)
        val claim = log.claim(account, entry(id), ByteArray(1)) as Claim.New
        val name = aName()

        // when
        RunningCommand(entry(id), claim.run).around {
            recorder.writeAround(account, name) { recorder.write(account, name, Ending.COMMITS) }
        }

        // then
        recorder.widgets(account, name) shouldBe 2
        rows.logged(account, id)?.state shouldBe "written"
    }

    @Test
    fun `finishing a command whose row was purged with its account doesn't fail`() {
        // given
        val account = anAccount()

        // when
        log.finish(account, CommandId.new(clock), RunId.new(), """{"result": null}""")

        // then
        rows.ids(account) shouldHaveSize 0
    }

    @Test
    fun `a command sent from inside a running command fails before it's claimed`() {
        // given
        val (account, person) = anAllowedPerson()
        val inner = CommandId.new(clock)
        val running = RunningCommand(entry(CommandId.new(clock)), RunId.new())

        // when
        val sent =
            runCatching {
                running.around {
                    send(
                        CountedCommand(account, aName()),
                        by = person,
                        commandId = inner,
                    )
                }
            }

        // then
        sent.exceptionOrNull().shouldBeInstanceOf<IllegalStateException>()
        rows.logged(account, inner).shouldBeNull()
    }

    @Test
    fun `a command sent from inside an open transaction fails, and the transaction rolls back`() {
        // given
        val (account, person) = anAllowedPerson()
        val name = aName()
        val inner = CommandId.new(clock)

        // when
        val sent =
            runCatching {
                recorder.writeAround(account, name) {
                    send(CountedCommand(account, aName()), by = person, commandId = inner)
                }
            }

        // then
        sent.exceptionOrNull().shouldBeInstanceOf<IllegalStateException>()
        recorder.widgets(account, name) shouldBe 0
        rows.logged(account, inner).shouldBeNull()
    }

    @Test
    fun `a request's command without an idempotency key is refused as missing`() {
        // given
        val (account, person) = anAllowedPerson()

        // when
        val command = CountedCommand(account, aName())
        val result = attempt { send(command, by = person, commandId = null) }

        // then
        refusalCode(result) shouldBe "request.idempotency_key.missing"
    }

    @Test
    fun `System's command without an id runs under one the dispatcher makes`() {
        // given
        val account = anAccount()
        gates.grant(SystemActor, account, TestPermissions.WIDGETS_COUNT)

        // when
        val counted = send(CountedCommand(account, aName()), by = SystemActor, commandId = null)

        // then
        val id = CommandId(UUID.fromString(counted.commandIdSeen))
        rows.logged(account, id)?.actorKind shouldBe "system"
        rows.logged(account, id)?.state shouldBe "done"
    }

    @Test
    fun `an unclaimed command runs again on a retry, each run logged under a fresh id`() {
        // given
        val person = aPerson()
        gates.grant(person, null, TestPermissions.WIDGETS_COUNT_OUTSIDE)
        val account = anAccount()
        val command = CountedOutsideCommand(aName(), writesIn = account)
        val key = CommandId.new(clock)
        val first = send(command, by = person, commandId = key)

        // when
        val second = send(command, by = person, commandId = key)

        // then
        second.runs shouldBe 2
        listOf(first.commandIdSeen, second.commandIdSeen).forEach {
            val logged = rows.logged(account, CommandId(UUID.fromString(it))).shouldNotBeNull()
            logged.state shouldBe "written"
            logged.claimed shouldBe false
        }
        rows.ids(account) shouldHaveSize 2
        rows.logged(account, key).shouldBeNull()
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
    fun `a listener's unclaimed command runs under the listener's id`() {
        // given
        val account = anAccount()
        gates.grant(SystemActor, null, TestPermissions.WIDGETS_COUNT_OUTSIDE)
        val id = CommandId.new(clock)

        // when
        val counted =
            CurrentCall(SystemActor, id, clock.instant(), causedBy = aPerson()).around {
                dispatcher.send(CountedOutsideCommand(aName(), writesIn = account))
            }

        // then
        counted.commandIdSeen shouldBe id.value.toString()
        rows.logged(account, id)?.state shouldBe "written"
    }

    @Test
    fun `a listener's unclaimed command that already wrote is refused as already done`() {
        // given
        val account = anAccount()
        gates.grant(SystemActor, null, TestPermissions.WIDGETS_COUNT_OUTSIDE)
        val id = CommandId.new(clock)
        val command = CountedOutsideCommand(aName(), writesIn = account)
        val call = CurrentCall(SystemActor, id, clock.instant(), causedBy = aPerson())
        call.around { dispatcher.send(command) }

        // when
        val again = call.around { attempt { dispatcher.send(command) } }

        // then
        refusalCode(again) shouldBe "command.already_done"
        recorder.widgets(account, command.name) shouldBe 1
    }

    @Test
    fun `a listener's unclaimed command that opens a second writing transaction fails loudly`() {
        // given
        val account = anAccount()
        gates.grant(SystemActor, null, TestPermissions.WIDGETS_COUNT_OUTSIDE)
        val command = CountedOutsideCommand(aName(), writesIn = account, writesTwice = true)
        val call =
            CurrentCall(SystemActor, CommandId.new(clock), clock.instant(), causedBy = aPerson())

        // when
        val failure =
            shouldThrow<IllegalStateException> { call.around { dispatcher.send(command) } }

        // then
        failure.message shouldContain "opened a second writing transaction"
        recorder.widgets(account, command.name) shouldBe 1
    }

    @Test
    fun `a command's row is seen only in its own account`() {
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

    @Test
    fun `deleteOld deletes an account's rows received before the moment, and keeps the rest`() {
        // given
        val (account, person) = anAllowedPerson()
        val old = CommandId.new(clock)
        val recent = CommandId.new(clock)
        send(CountedCommand(account, aName()), by = person, commandId = old)
        send(CountedCommand(account, aName()), by = person, commandId = recent)
        rows.backdateReceipt(account, old, Duration.ofDays(91))

        // when
        val deleted = log.deleteOld(account, clock.instant().minus(Duration.ofDays(90)))

        // then
        deleted shouldBe 1
        rows.ids(account) shouldBe listOf(recent.value)
    }

    @Test
    fun `a writing transaction under a run that holds no row fails loudly`() {
        // given
        val account = anAccount()
        val id = CommandId.new(clock)

        // when, then
        shouldThrow<IllegalStateException> {
            recorderWriteAs(RunningCommand(entry(id), RunId.new()), account)
        }
    }

    private fun recorderWriteAs(
        running: RunningCommand,
        account: AccountId,
        name: String = aName(),
    ) = running.around { recorder.write(account, name, Ending.COMMITS) }

    private fun <T> race(claim: () -> T): List<T> {
        val start = CountDownLatch(1)
        return Executors.newFixedThreadPool(RACERS).use { pool ->
            List(RACERS) {
                pool.submit(
                    Callable {
                        start.await()
                        claim()
                    },
                )
            }.also { start.countDown() }
                .map { it.get() }
        }
    }

    private fun entry(id: CommandId) =
        LogEntry(id, "account:widgets:count", "system", null, clock.instant(), clock.instant())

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
