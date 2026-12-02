package com.lumeserve.api.platform.event

import org.jooq.DSLContext
import org.springframework.stereotype.Component
import java.time.Instant
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

@Component
class EventDeliveries(
    private val db: DSLContext,
) {
    fun attempt(
        listener: String,
        event: EventId,
    ): Int =
        db
            .fetchOptional(
                """
                select coalesce(completion_attempts, 1) from platform.event_publication
                where listener_id = ? and (serialized_event::jsonb #>> '{header,eventId}') = ?
                order by publication_date desc
                limit 1
                """.trimIndent(),
                listener,
                event.value.toString(),
            ).map { it.get(0, Int::class.java) }
            .orElse(1)

    fun stuck(listener: String): Long =
        db
            .fetchSingle(
                """
                select count(*) from platform.event_publication
                where listener_id = ? and completion_date is null
                    and coalesce(completion_attempts, 1)
                        - case when status = 'FAILED' then 0 else 1 end >= ?
                """.trimIndent(),
                listener,
                STUCK_AFTER,
            ).get(0, Long::class.java)

    fun deleteDelivered(before: Instant): Int =
        db.execute(
            "delete from platform.event_publication " +
                "where status = 'COMPLETED' and completion_date < ?::timestamptz",
            before.truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC),
        )

    companion object {
        const val STUCK_AFTER = 10
    }
}
