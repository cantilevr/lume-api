package com.lumeserve.api.platform.testing.fixtures.module

import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.platform.error.Refused
import com.lumeserve.api.shared.AccountId
import org.jooq.DSLContext
import org.springframework.boot.test.context.TestComponent
import org.springframework.transaction.annotation.Transactional
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

@TestComponent
class Recorder(
    private val db: DSLContext,
) {
    private val runs = ConcurrentHashMap<String, AtomicInteger>()

    fun run(name: String): Int = runs.computeIfAbsent(name) { AtomicInteger() }.incrementAndGet()

    fun runsOf(name: String): Int = runs[name]?.get() ?: 0

    @Transactional
    fun write(
        @InAccount account: AccountId,
        name: String,
        refuses: Boolean,
    ): String? {
        db.execute(
            "insert into test_module.widget (account_id, id, name) values (?, ?, ?)",
            account.value,
            UUID.randomUUID(),
            name,
        )
        if (refuses) throw Refused("fixture.widget.refused")
        return db
            .fetchSingle(
                "select current_setting('app.command_id', true)",
            ).get(0, String::class.java)
    }
}
