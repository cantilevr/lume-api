package com.lumeserve.fixture.module

import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.PersonId
import org.jooq.DSLContext
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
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
    fun countAsPerson(
        @InAccount person: PersonId,
    ): Int = db.fetchSingle("select count(*) from test_module.widget").get(0, Int::class.java)
}
