package com.lumeserve.fixture.module

import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.platform.command.OutsideAccount
import com.lumeserve.api.shared.AccountId
import org.jooq.DSLContext
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
@Suppress("UnusedParameter")
class TestThings(
    private val db: DSLContext,
) {
    @Transactional
    fun add(
        @InAccount account: AccountId,
        name: String,
        carrying: AccountId = account,
    ): UUID {
        val id = UUID.randomUUID()
        db.execute(
            "insert into test_module.test_thing (account_id, id, name) values (?, ?, ?)",
            carrying.value,
            id,
            name,
        )
        return id
    }

    @Transactional(readOnly = true)
    fun nameOf(
        @InAccount account: AccountId,
        id: UUID,
    ): String? =
        db
            .fetchOptional("select name from test_module.test_thing where id = ?", id)
            .map { it.get(0, String::class.java) }
            .orElse(null)

    @Transactional
    fun rename(
        @InAccount account: AccountId,
        id: UUID,
        name: String,
    ): Int = db.execute("update test_module.test_thing set name = ? where id = ?", name, id)

    @Transactional
    fun remove(
        @InAccount account: AccountId,
        id: UUID,
    ): Int = db.execute("delete from test_module.test_thing where id = ?", id)

    @Transactional(readOnly = true)
    @OutsideAccount
    fun countOutside(): Int =
        db.fetchSingle("select count(*) from test_module.test_thing").get(0, Int::class.java)
}
