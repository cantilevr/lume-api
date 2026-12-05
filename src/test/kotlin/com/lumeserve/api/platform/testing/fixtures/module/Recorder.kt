package com.lumeserve.api.platform.testing.fixtures.module

import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.error.Refused
import com.lumeserve.api.platform.error.TryLater
import com.lumeserve.api.platform.error.Unavailable
import com.lumeserve.api.platform.testing.fixtures.module.jooq.tables.references.WIDGET
import com.lumeserve.api.shared.AccountId
import org.jooq.DSLContext
import org.springframework.boot.test.context.TestComponent
import org.springframework.transaction.annotation.Transactional
import java.time.Duration
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

@TestComponent
class Recorder(
    private val db: DSLContext,
    private val command: FixtureCommand,
) {
    private val runs = ConcurrentHashMap<String, AtomicInteger>()

    fun run(name: String): Int = runs.computeIfAbsent(name) { AtomicInteger() }.incrementAndGet()

    fun runsOf(name: String): Int = runs[name]?.get() ?: 0

    @Transactional
    fun write(
        @InAccount account: AccountId,
        name: String,
        ending: Ending,
    ): String? {
        insert(account, name)
        val failure =
            when (ending) {
                Ending.COMMITS -> null
                Ending.REFUSES -> Refused("fixture.widget.refused", mapOf("name" to name))
                Ending.TRIES_LATER -> TryLater("fixture.widget.busy", Duration.ofSeconds(2))
                Ending.UNAVAILABLE -> Unavailable(PlatformErrors.SERVER_UNAVAILABLE)
                Ending.FAILS -> IllegalStateException("the fixture fails after writing")
            }
        failure?.let { throw it }
        return db
            .fetchSingle("select current_setting('app.command_id', true)")
            .get(0, String::class.java)
    }

    @Transactional
    fun writeAround(
        @InAccount account: AccountId,
        name: String,
        inside: () -> Unit,
    ) {
        command.logUnlessRunning(account)
        insert(account, name)
        inside()
    }

    @Suppress("UnusedParameter")
    @Transactional(readOnly = true)
    fun widgets(
        @InAccount account: AccountId,
        name: String,
    ): Int = db.fetchCount(WIDGET, WIDGET.NAME.eq(name))

    private fun insert(
        account: AccountId,
        name: String,
    ) {
        db
            .insertInto(WIDGET)
            .set(WIDGET.ACCOUNT_ID, account.value)
            .set(WIDGET.ID, UUID.randomUUID())
            .set(WIDGET.NAME, name)
            .execute()
    }

    enum class Ending { COMMITS, REFUSES, TRIES_LATER, UNAVAILABLE, FAILS }
}
