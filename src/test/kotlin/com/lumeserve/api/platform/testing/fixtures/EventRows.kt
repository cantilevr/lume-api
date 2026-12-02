package com.lumeserve.api.platform.testing.fixtures

import com.lumeserve.api.platform.event.EventId
import org.jooq.DSLContext
import org.springframework.boot.test.context.TestComponent
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

@TestComponent
class EventRows(
    private val db: DSLContext,
) {
    fun of(event: EventId): List<Row> =
        rowsWhere("(serialized_event::jsonb #>> '{header,eventId}') = ?", event.value.toString())

    fun withName(name: String): List<Row> =
        rowsWhere("(serialized_event::jsonb ->> 'name') = ?", name)

    fun fail(
        id: UUID,
        attempts: Int,
        lastTriedAt: Instant,
    ) {
        db.execute(
            "update platform.event_publication set status = 'FAILED', completion_attempts = ?, " +
                "last_resubmission_date = ?::timestamptz where id = ?",
            attempts,
            lastTriedAt.atOffset(ZoneOffset.UTC),
            id,
        )
    }

    fun complete(
        id: UUID,
        at: Instant,
    ) {
        db.execute(
            "update platform.event_publication " +
                "set status = 'COMPLETED', completion_date = ?::timestamptz where id = ?",
            at.atOffset(ZoneOffset.UTC),
            id,
        )
    }

    private fun rowsWhere(
        condition: String,
        value: String,
    ): List<Row> =
        db
            .fetch(
                "select id, listener_id, status, completion_attempts, completion_date, " +
                    "serialized_event from platform.event_publication " +
                    "where $condition order by publication_date",
                value,
            ).map {
                Row(
                    it.get(0, UUID::class.java),
                    it.get(1, String::class.java),
                    it.get(2, String::class.java),
                    it.get(3, Int::class.java),
                    it.get(4, OffsetDateTime::class.java)?.toInstant(),
                    it.get(5, String::class.java),
                )
            }

    data class Row(
        val id: UUID,
        val listener: String,
        val status: String?,
        val attempts: Int?,
        val completedAt: Instant?,
        val json: String,
    )
}
