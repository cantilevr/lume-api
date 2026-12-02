package com.lumeserve.api.platform.testing.fixtures.module

import com.lumeserve.api.platform.command.EveryAccount
import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.platform.command.OutsideAccount
import com.lumeserve.api.platform.testing.fixtures.module.jooq.tables.references.WIDGET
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
    fun countOutsideInside(
        @InAccount outer: AccountId,
    ): Int = widgets.countOutside()

    @Transactional(readOnly = true)
    @OutsideAccount
    fun nameOfInsideOutside(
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
    ): Int = db.fetchCount(WIDGET)

    @Transactional(readOnly = true)
    fun countAsPerson(
        @InAccount person: PersonId,
    ): Int = db.fetchCount(WIDGET)

    @Transactional(readOnly = true)
    fun adminSettingInside(
        @InAccount outer: AccountId,
    ): String? = widgets.adminSetting()

    @Transactional(readOnly = true)
    @EveryAccount
    fun countOutsideInsideEvery(): Int = widgets.countOutside()

    @Transactional(readOnly = true)
    @EveryAccount
    fun adminSettingInsideEvery(): String? = widgets.adminSetting()

    @Transactional(readOnly = true)
    @EveryAccount
    fun nameOfInsideEvery(
        account: AccountId,
        id: UUID,
    ): String? = widgets.nameOf(account, id)
}
