package com.lumeserve.api.platform.event

import com.lumeserve.api.platform.persistence.jooq.tables.references.EVENT_PUBLICATION
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.impl.DSL.coalesce
import org.jooq.impl.DSL.inline
import org.jooq.impl.DSL.jsonbGetAttribute
import org.jooq.impl.DSL.jsonbGetAttributeAsText
import org.jooq.impl.DSL.`when`
import org.jooq.impl.SQLDataType
import org.springframework.stereotype.Component
import java.time.Instant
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
            .select(attempts())
            .from(EVENT_PUBLICATION)
            .where(EVENT_PUBLICATION.LISTENER_ID.eq(listener))
            .and(eventIdOf().eq(event.value.toString()))
            .orderBy(EVENT_PUBLICATION.PUBLICATION_DATE.desc())
            .limit(1)
            .fetchOne { (attempt) -> attempt }
            ?: 1

    fun stuck(listener: String): Long =
        db
            .fetchCount(
                EVENT_PUBLICATION,
                EVENT_PUBLICATION.LISTENER_ID
                    .eq(listener)
                    .and(EVENT_PUBLICATION.COMPLETION_DATE.isNull)
                    .and(failures().ge(STUCK_AFTER)),
            ).toLong()

    fun deleteDelivered(before: Instant): Int =
        db
            .deleteFrom(EVENT_PUBLICATION)
            .where(EVENT_PUBLICATION.STATUS.eq(COMPLETED))
            .and(EVENT_PUBLICATION.COMPLETION_DATE.lt(before.truncatedTo(ChronoUnit.MICROS)))
            .execute()

    private fun attempts(): Field<Int?> = coalesce(EVENT_PUBLICATION.COMPLETION_ATTEMPTS, inline(1))

    private fun failures(): Field<Int?> =
        attempts().minus(
            `when`(EVENT_PUBLICATION.STATUS.eq(FAILED), inline(0)).otherwise(inline(1)),
        )

    private fun eventIdOf(): Field<String?> =
        jsonbGetAttributeAsText(
            jsonbGetAttribute(EVENT_PUBLICATION.SERIALIZED_EVENT.cast(SQLDataType.JSONB), "header"),
            "eventId",
        )

    companion object {
        const val STUCK_AFTER = 10
        private const val COMPLETED = "COMPLETED"
        private const val FAILED = "FAILED"
    }
}
