package com.lumeserve.api.platform.testing.fixtures

import com.lumeserve.api.platform.event.EventId
import com.lumeserve.api.platform.persistence.jooq.tables.records.EventPublicationRecord
import com.lumeserve.api.platform.persistence.jooq.tables.references.EVENT_PUBLICATION
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.JSONB
import org.jooq.impl.DSL.jsonbGetAttribute
import org.jooq.impl.DSL.jsonbGetAttributeAsText
import org.jooq.impl.SQLDataType
import org.springframework.boot.test.context.TestComponent
import java.time.Instant
import java.util.UUID

@TestComponent
class EventRows(
    private val db: DSLContext,
) {
    fun of(event: EventId): List<Row> =
        rowsWhere(
            jsonbGetAttributeAsText(jsonbGetAttribute(serialized(), "header"), "eventId")
                .eq(event.value.toString()),
        )

    fun withName(name: String): List<Row> =
        rowsWhere(jsonbGetAttributeAsText(serialized(), "name").eq(name))

    fun fail(
        id: UUID,
        attempts: Int,
        lastTriedAt: Instant,
    ) {
        db
            .update(EVENT_PUBLICATION)
            .set(EVENT_PUBLICATION.STATUS, "FAILED")
            .set(EVENT_PUBLICATION.COMPLETION_ATTEMPTS, attempts)
            .set(EVENT_PUBLICATION.LAST_RESUBMISSION_DATE, lastTriedAt)
            .where(EVENT_PUBLICATION.ID.eq(id))
            .execute()
    }

    fun complete(
        id: UUID,
        at: Instant,
    ) {
        db
            .update(EVENT_PUBLICATION)
            .set(EVENT_PUBLICATION.STATUS, "COMPLETED")
            .set(EVENT_PUBLICATION.COMPLETION_DATE, at)
            .where(EVENT_PUBLICATION.ID.eq(id))
            .execute()
    }

    private fun serialized(): Field<JSONB?> =
        EVENT_PUBLICATION.SERIALIZED_EVENT.cast(SQLDataType.JSONB)

    private fun rowsWhere(condition: Condition): List<Row> =
        db
            .selectFrom(EVENT_PUBLICATION)
            .where(condition)
            .orderBy(EVENT_PUBLICATION.PUBLICATION_DATE)
            .fetch(::rowOf)

    private fun rowOf(it: EventPublicationRecord) =
        Row(
            it.id,
            it.listenerId,
            it.status,
            it.completionAttempts,
            it.completionDate,
            it.serializedEvent,
        )

    data class Row(
        val id: UUID,
        val listener: String,
        val status: String?,
        val attempts: Int?,
        val completedAt: Instant?,
        val json: String,
    )
}
