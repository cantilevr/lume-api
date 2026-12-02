package com.lumeserve.api.platform.testing.fixtures.module

import com.lumeserve.api.platform.command.EveryAccount
import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.platform.command.OutsideAccount
import com.lumeserve.api.platform.testing.fixtures.module.jooq.tables.references.WIDGET
import com.lumeserve.api.platform.testing.fixtures.module.jooq.tables.references.WIDGET_PART
import com.lumeserve.api.shared.AccountId
import org.jooq.DSLContext
import org.jooq.impl.DSL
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
        db
            .insertInto(WIDGET)
            .set(WIDGET.ACCOUNT_ID, carrying.value)
            .set(WIDGET.ID, id)
            .set(WIDGET.NAME, name)
            .execute()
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
            db
                .insertInto(WIDGET_PART)
                .set(WIDGET_PART.ACCOUNT_ID, account.value)
                .set(WIDGET_PART.ID, id)
                .set(WIDGET_PART.WIDGET_ID, widget)
                .execute()
            id
        }
    }

    @Transactional
    fun addOutsideCommand(
        @InAccount account: AccountId,
        name: String,
    ) {
        db
            .insertInto(WIDGET)
            .set(WIDGET.ACCOUNT_ID, account.value)
            .set(WIDGET.ID, UUID.randomUUID())
            .set(WIDGET.NAME, name)
            .execute()
    }

    @Transactional(readOnly = true)
    fun nameOf(
        @InAccount account: AccountId,
        id: UUID,
    ): String? =
        db
            .select(WIDGET.NAME)
            .from(WIDGET)
            .where(WIDGET.ID.eq(id))
            .fetchOne { (name) -> name }

    @Transactional
    fun rename(
        @InAccount account: AccountId,
        id: UUID,
        name: String,
    ): Int {
        command.logUnlessRunning(account)
        return db
            .update(WIDGET)
            .set(WIDGET.NAME, name)
            .where(WIDGET.ID.eq(id))
            .execute()
    }

    @Transactional
    fun remove(
        @InAccount account: AccountId,
        id: UUID,
    ): Int {
        command.logUnlessRunning(account)
        return db.deleteFrom(WIDGET).where(WIDGET.ID.eq(id)).execute()
    }

    @Transactional
    fun moveTo(
        @InAccount account: AccountId,
        id: UUID,
        to: AccountId,
    ): Int {
        command.logUnlessRunning(account)
        return db
            .update(WIDGET)
            .set(WIDGET.ACCOUNT_ID, to.value)
            .where(WIDGET.ID.eq(id))
            .execute()
    }

    @Transactional(readOnly = true)
    fun countIn(
        @InAccount account: AccountId,
    ): Int = db.fetchCount(WIDGET)

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW)
    fun countInNewTransaction(): Int = db.fetchCount(WIDGET)

    @Transactional(readOnly = true)
    @OutsideAccount
    fun countOutside(): Int = db.fetchCount(WIDGET)

    @Transactional(readOnly = true)
    @EveryAccount
    fun adminSetting(): String? = setting("app.admin")

    @Transactional(readOnly = true)
    @EveryAccount
    fun accountSettingEvery(): String? = setting("app.account_id")

    @Transactional(readOnly = true)
    fun adminSettingIn(
        @InAccount account: AccountId,
    ): String? = setting("app.admin")

    private fun setting(name: String): String? =
        db.fetchValue(DSL.field("current_setting({0}, true)", String::class.java, DSL.inline(name)))
}
