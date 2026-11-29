package com.lumeserve.api.platform.jobs

import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.testing.UseCaseTest
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Test
import java.time.Clock

class DefaultAccountDirectoryTest(
    dispatcher: Dispatcher,
    clock: Clock,
    private val accounts: AccountDirectory,
) : UseCaseTest(dispatcher, clock) {
    @Test
    fun `until account provides the directory, no accounts are open`() {
        // when
        val open = accounts.openAccounts()

        // then
        accounts.shouldBeInstanceOf<NoAccountDirectory>()
        open.shouldBeEmpty()
    }
}
