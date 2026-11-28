package com.lumeserve.api.platform.testing.fixtures.module

import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.PersonId
import org.jooq.DSLContext
import org.springframework.boot.test.context.TestComponent
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@TestComponent
@Suppress("UnusedParameter")
class NestedWidgets(
    private val widgets: Widgets,
    private val db: DSLContext,
) {
    @Transactional(readOnly = true)
    fun nameOfInside(
        @InAccount outer: AccountId,
        account: AccountId,
        id: UUID,
    ): String? = widgets.nameOf(account, id)

    @Transactional(readOnly = true)
    fun countInNewTransactionInside(
        @InAccount outer: AccountId,
    ): Int = widgets.countInNewTransaction()

    @Transactional(readOnly = true)
    fun countInMaybeAccount(
        @InAccount account: AccountId?,
    ): Int = db.fetchSingle("select count(*) from test_module.widget").get(0, Int::class.java)

    @Transactional(readOnly = true)
    fun countAsPerson(
        @InAccount person: PersonId,
    ): Int = db.fetchSingle("select count(*) from test_module.widget").get(0, Int::class.java)
}
