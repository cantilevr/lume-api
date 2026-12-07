package com.lumeserve.api.platform.jobs

import org.springframework.core.env.PropertyResolver
import org.springframework.format.annotation.DurationFormat
import org.springframework.format.datetime.standard.DurationFormatterUtils
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.scheduling.support.CronExpression
import org.springframework.util.StringUtils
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
        val shortestFixed = schedules.mapNotNull { fixed(it) }.minOrNull()
        if (shortestFixed != null) return shortestFixed
        val crons = schedules.mapNotNull { cron(it) }
        return if (crons.isEmpty()) null else longestGap(crons, now)
    }

    private fun fixed(scheduled: Scheduled): Duration? =
        duration(scheduled.fixedRate, scheduled.fixedRateString, scheduled)
            ?: duration(scheduled.fixedDelay, scheduled.fixedDelayString, scheduled)

    private fun duration(
        amount: Long,
        text: String,
        scheduled: Scheduled,
    ): Duration? {
        val unit = scheduled.timeUnit.toChronoUnit()
        val resolved = properties.resolveRequiredPlaceholders(text).trim()
        return when {
            amount >= 0 -> {
                Duration.of(amount, unit)
            }

            resolved.isEmpty() -> {
                null
            }

            else -> {
                DurationFormatterUtils.detectAndParse(
                    resolved,
                    DurationFormat.Unit.fromChronoUnit(unit),
                )
            }
        }
    }

    private fun cron(scheduled: Scheduled): ZonedCron? {
        val expression = properties.resolveRequiredPlaceholders(scheduled.cron).trim()
        if (expression.isEmpty() || expression == Scheduled.CRON_DISABLED) return null
        return ZonedCron(CronExpression.parse(expression), zone(scheduled))
    }

    private fun zone(scheduled: Scheduled): ZoneId {
        val zone = properties.resolveRequiredPlaceholders(scheduled.zone).trim()
        return if (zone.isEmpty()) {
            ZoneId.systemDefault()
        } else {
            StringUtils
                .parseTimeZoneString(
                    zone,
                ).toZoneId()
        }
    }

    private fun longestGap(
        crons: List<ZonedCron>,
        now: Instant,
    ): Duration? {
        val until = now.plus(HORIZON)
        val each = crons.map { runs(it, now, until) }.filter { it.isNotEmpty() }
        val cutoff = each.minOfOrNull { it.last() } ?: return null
        val runs =
            each
                .flatten()
                .filter { !it.isAfter(cutoff) }
                .distinct()
                .sorted()
        return runs.zipWithNext { earlier, later -> Duration.between(earlier, later) }.maxOrNull()
    }

    private fun runs(
        cron: ZonedCron,
        now: Instant,
        until: Instant,
    ): List<Instant> {
        val runs = mutableListOf<Instant>()
        var next: ZonedDateTime? = cron.expression.next(now.atZone(cron.zone))
        while (next != null) {
            runs += next.toInstant()
            if (!next.toInstant().isBefore(until)) break
            next = cron.expression.next(next)
        }
        return runs
    }

    private data class ZonedCron(
        val expression: CronExpression,
        val zone: ZoneId,
    )

    private companion object {
        val HORIZON: Duration = Duration.ofDays(8)
    }
}
