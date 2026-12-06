package com.lumeserve.api.account.internal.adapter.job

import com.lumeserve.api.account.internal.core.application.service.LogoFiles
import com.lumeserve.api.account.testing.AccountBuilder
import com.lumeserve.api.account.testing.AccountFixtures
import com.lumeserve.api.platform.command.CommandId
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.files.FileBytes
import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.platform.files.FileKeys
import com.lumeserve.api.platform.files.FileType
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.CommandRows
import com.lumeserve.api.platform.testing.fixtures.FakeFileStore
import com.lumeserve.api.platform.testing.fixtures.TestClock
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Module
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.collections.shouldHaveSize
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import org.springframework.context.annotation.Import
import java.time.Duration
import java.time.Instant

@Isolated
@Import(AccountFixtures::class, CommandRows::class)
class UnusedLogoSweepTest(
    dispatcher: Dispatcher,
    private val clock: TestClock,
    private val accounts: AccountBuilder,
    private val files: FakeFileStore,
    private val commands: CommandRows,
    private val sweep: UnusedLogoSweep,
) : UseCaseTest(dispatcher, clock) {
    @Test
    fun `deletes each account's files a day old that aren't its logo, and nothing else`() {
        // given
        val now = clock.now()
        val cutoff = now - LogoFiles.KEPT_UNUSED
        val withLogo = AccountId.new(clock)
        val logo = aFile(withLogo, at = cutoff - OLD)
        accounts.anAccount(withLogo, logo = logo)
        val withoutLogo = accounts.anAccount().id
        val gone =
            listOf(
                aFile(withLogo, at = cutoff - OLD),
                aFile(withLogo, at = cutoff),
                aFile(withoutLogo, at = cutoff),
            )
        val kept =
            listOf(
                logo,
                aFile(withLogo, at = cutoff + TICK),
                aFile(withoutLogo, at = now),
                aPendingFile(withLogo, at = cutoff - OLD),
            )

        // when
        sweep.run()

        // then
        val left = files.files.keys.filter { it in gone + kept }
        left shouldContainExactlyInAnyOrder kept
        listOf(withLogo, withoutLogo).forEach { account ->
            commands
                .ids(account)
                .mapNotNull { commands.logged(account, CommandId(it)) }
                .filter { it.name == "account:logos:sweep" } shouldHaveSize 1
        }
    }

    private fun aFile(
        account: AccountId,
        at: Instant,
    ) = putAt(FileKeys.final(account, Module.ACCOUNT, FileType.PNG), at)

    private fun aPendingFile(
        account: AccountId,
        at: Instant,
    ) = putAt(FileKeys.pending(account), at)

    private fun putAt(
        key: FileKey,
        at: Instant,
    ): FileKey {
        val now = clock.now()
        clock.set(at)
        files.put(key, FileBytes.PNG)
        clock.set(now)
        return key
    }

    private companion object {
        val TICK: Duration = Duration.ofNanos(1_000)
        val OLD: Duration = Duration.ofDays(10)
    }
}
