package com.lumeserve.api.identity.testing

import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.references.MAGIC_LINK
import com.lumeserve.api.identity.internal.adapter.persistence.jooq.tables.references.SESSION
import com.lumeserve.api.identity.internal.core.application.port.MagicLinkRepository
import com.lumeserve.api.identity.internal.core.application.port.SessionRepository
import com.lumeserve.api.identity.internal.core.domain.MagicLink
import com.lumeserve.api.identity.internal.core.domain.Session
import com.lumeserve.api.platform.command.OutsideAccount
import com.lumeserve.api.platform.security.SessionId
import com.lumeserve.api.shared.MagicLinkId
import org.jooq.DSLContext
import org.springframework.boot.test.context.TestComponent
import org.springframework.transaction.annotation.Transactional

@TestComponent
class SweptRows(
    private val links: MagicLinkRepository,
    private val sessions: SessionRepository,
    private val db: DSLContext,
) {
    @Transactional
    @OutsideAccount
    fun insert(vararg rows: MagicLink) = rows.forEach(links::insert)

    @Transactional
    @OutsideAccount
    fun insert(vararg rows: Session) = rows.forEach(sessions::insert)

    @Transactional(readOnly = true)
    @OutsideAccount
    fun linksLeftOf(ids: Collection<MagicLinkId>): Set<MagicLinkId> =
        db
            .select(MAGIC_LINK.ID)
            .from(MAGIC_LINK)
            .where(MAGIC_LINK.ID.`in`(ids.map { it.value }))
            .fetchSet { (id) -> MagicLinkId(checkNotNull(id)) }

    @Transactional(readOnly = true)
    @OutsideAccount
    fun sessionsLeftOf(ids: Collection<SessionId>): Set<SessionId> =
        db
            .select(SESSION.ID)
            .from(SESSION)
            .where(SESSION.ID.`in`(ids.map { it.value }))
            .fetchSet { (id) -> SessionId(checkNotNull(id)) }
}
