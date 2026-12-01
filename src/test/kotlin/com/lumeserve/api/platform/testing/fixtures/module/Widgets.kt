package com.lumeserve.api.platform.testing.fixtures.module

import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.platform.command.OutsideAccount
import com.lumeserve.api.shared.AccountId
import org.jooq.DSLContext
import org.springframework.boot.test.context.TestComponent
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@TestComponent
@Suppress("UnusedParameter")
class Widgets(
    private val db: DSLContext,
    private val command: FixtureCommand,
) {
    @Transactional
    fun add(
        @InAccount account: AccountId,
        name: String,
        carrying: AccountId = account,
    ): UUID {
        command.logUnlessRunning(account)
        val id = UUID.randomUUID()
        db.execute(
            "insert into test_module.widget (account_id, id, name) values (?, ?, ?)",
            carrying.value,
            id,
            name,
        )
        return id
    }

    @Transactional
    fun addParts(
        @InAccount account: AccountId,
        widget: UUID,
        count: Int,
    ): List<UUID> {
        command.logUnlessRunning(account)
        return List(count) {
            val id = UUID.randomUUID()
            db.execute(
                "insert into test_module.widget_part (account_id, id, widget_id) values (?, ?, ?)",
                account.value,
                id,
                widget,
            )
            id
        }
    }

    @Transactional
    fun addOutsideCommand(
        @InAccount account: AccountId,
        name: String,
    ) {
        db.execute(
            "insert into test_module.widget (account_id, id, name) values (?, ?, ?)",
            account.value,
            UUID.randomUUID(),
            name,
        )
    }

    @Transactional(readOnly = true)
    fun nameOf(
        @InAccount account: AccountId,
        id: UUID,
    ): String? =
        db
            .fetchOptional("select name from test_module.widget where id = ?", id)
            .map { it.get(0, String::class.java) }
            .orElse(null)

    @Transactional
    fun rename(
        @InAccount account: AccountId,
        id: UUID,
        name: String,
    ): Int {
        command.logUnlessRunning(account)
        return db.execute("update test_module.widget set name = ? where id = ?", name, id)
    }

    @Transactional
    fun remove(
        @InAccount account: AccountId,
        id: UUID,
    ): Int {
        command.logUnlessRunning(account)
        return db.execute("delete from test_module.widget where id = ?", id)
    }

    @Transactional
    fun moveTo(
        @InAccount account: AccountId,
        id: UUID,
        to: AccountId,
    ): Int {
        command.logUnlessRunning(account)
        return db.execute("update test_module.widget set account_id = ? where id = ?", to.value, id)
    }

    @Transactional(readOnly = true)
    fun countIn(
        @InAccount account: AccountId,
    ): Int = db.fetchSingle("select count(*) from test_module.widget").get(0, Int::class.java)

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW)
    fun countInNewTransaction(): Int =
        db.fetchSingle("select count(*) from test_module.widget").get(0, Int::class.java)

    @Transactional(readOnly = true)
    @OutsideAccount
    fun countOutside(): Int =
        db.fetchSingle("select count(*) from test_module.widget").get(0, Int::class.java)
}
