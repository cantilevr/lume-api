package com.lumeserve.api.platform.command

import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import com.lumeserve.api.shared.AccountId
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import java.time.Clock
import java.time.Duration
import java.util.UUID

@SpringBootTest
@Import(TestDatabase::class, TestClock::class, CommandRows::class)
class ClearResultsTest(
    private val log: CommandLog,
    private val rows: CommandRows,
    private val clock: Clock,
) {
    @Test
    fun `clearing results deletes claims over 24 hours old and claims left running over an hour`() {
        // given
        val oldResult = aDoneClaim(Duration.ofHours(25))
        val youngResult = aDoneClaim(Duration.ofHours(23))
        val oldWritten = aClaim(Duration.ofHours(25)).also { rows.setState(it, "written") }
        val staleClaim = aClaim(Duration.ofMinutes(61))
        val runningClaim = aClaim(Duration.ofMinutes(59))

        // when
        log.clearResults()

        // then
        rows.stateOf(oldResult).shouldBeNull()
        rows.stateOf(youngResult) shouldBe "done"
        rows.stateOf(oldWritten).shouldBeNull()
        rows.stateOf(staleClaim).shouldBeNull()
        rows.stateOf(runningClaim) shouldBe "running"
    }

    private fun aDoneClaim(age: Duration): CommandId {
        val id = CommandId.new(clock)
        val claim = log.claim(AccountId(UUID.randomUUID()), id, ByteArray(0)) as Claim.New
        log.finish(id, claim.run, "{}")
        rows.backdate(id, age)
        return id
    }

    private fun aClaim(age: Duration): CommandId {
        val id = CommandId.new(clock)
        log.claim(AccountId(UUID.randomUUID()), id, ByteArray(0))
        rows.backdate(id, age)
        return id
    }
}
