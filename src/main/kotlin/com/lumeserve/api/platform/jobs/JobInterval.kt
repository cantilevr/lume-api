package com.lumeserve.api.platform.jobs

import org.springframework.core.env.PropertyResolver
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.scheduling.support.CronExpression
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

class JobInterval(
    private val properties: PropertyResolver,
) {
    fun of(
        schedules: Collection<Scheduled>,
        now: Instant,
    ): Duration? {
        val fixed = schedules.mapNotNull { fixed(it) }
        val crons = schedules.mapNotNull { cron(it) }
        val longestCronGap = if (crons.isEmpty()) null else longestGap(crons, now)
        return (fixed + listOfNotNull(longestCronGap)).maxOrNull()
    }

    private fun fixed(scheduled: Scheduled): Duration? =
        duration(scheduled.fixedRate, scheduled.fixedRateString, scheduled)
            ?: duration(scheduled.fixedDelay, scheduled.fixedDelayString, scheduled)

    private fun duration(
        amount: Long,
        text: String,
        scheduled: Scheduled,
    ): Duration? {
        val resolved = properties.resolveRequiredPlaceholders(text).trim()
        return when {
            amount >= 0 -> Duration.of(amount, scheduled.timeUnit.toChronoUnit())
            resolved.isEmpty() -> null
            resolved.startsWith("P", ignoreCase = true) -> Duration.parse(resolved)
            else -> Duration.of(resolved.toLong(), scheduled.timeUnit.toChronoUnit())
        }
    }

    private fun cron(scheduled: Scheduled): ZonedCron? {
        val expression = properties.resolveRequiredPlaceholders(scheduled.cron).trim()
        if (expression.isEmpty() || expression == Scheduled.CRON_DISABLED) return null
        val zone = properties.resolveRequiredPlaceholders(scheduled.zone).trim()
        return ZonedCron(
            CronExpression.parse(expression),
            if (zone.isEmpty()) ZoneId.systemDefault() else ZoneId.of(zone),
        )
    }

    private fun longestGap(
        crons: List<ZonedCron>,
        now: Instant,
    ): Duration? {
        val runs = crons.flatMap { runs(it, now) }.distinct().sorted()
        return runs.zipWithNext { earlier, later -> Duration.between(earlier, later) }.maxOrNull()
    }

    private fun runs(
        cron: ZonedCron,
        now: Instant,
    ): List<Instant> {
        val first = cron.expression.next(now.atZone(cron.zone)) ?: return emptyList()
        val until = first.plus(HORIZON)
        return generateSequence(first) { cron.expression.next(it) }
            .takeWhileInclusive { it.isBefore(until) }
            .map(ZonedDateTime::toInstant)
            .toList()
    }

    private fun <T> Sequence<T>.takeWhileInclusive(keep: (T) -> Boolean): Sequence<T> =
        sequence {
            for (item in this@takeWhileInclusive) {
                yield(item)
                if (!keep(item)) break
            }
        }

    private data class ZonedCron(
        val expression: CronExpression,
        val zone: ZoneId,
    )

    private companion object {
        val HORIZON: Duration = Duration.ofDays(8)
    }
}
