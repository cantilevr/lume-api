package com.lumeserve.api.platform.limits

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.lang.Math.ceilDiv
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

@Component
class RateLimits(
    private val settings: LimitSettings,
    private val clock: Clock,
) {
    private val counts = ConcurrentHashMap<LimitKey, Count>()

    fun take(
        rule: LimitRule,
        key: String,
    ): Duration? {
        val now = clock.instant()
        val limit = settings.limitOf(rule)
        var wait: Duration? = null
        counts.compute(LimitKey(rule, key)) { _, count ->
            val current = (count ?: Count.NONE).at(indexOf(now, rule))
            wait = current.waitFor(limit, now, rule.window)
            if (wait == null) current.plusOne() else current
        }
        return wait
    }

    @Scheduled(cron = "\${lume.limits.sweep-cron:0 * * * * *}")
    @SchedulerLock(name = "sweep-limits", lockAtLeastFor = "PT30S")
    fun sweep(): Int? {
        val now = clock.instant()
        var forgotten = 0
        counts.keys.forEach { key ->
            counts.computeIfPresent(key) { _, count ->
                if (indexOf(now, key.rule) - count.index < FORGOTTEN_AFTER) {
                    count
                } else {
                    forgotten++
                    null
                }
            }
        }
        return forgotten
    }

    private fun indexOf(
        now: Instant,
        rule: LimitRule,
    ): Long = now.toEpochMilli() / rule.window.toMillis()

    private data class Count(
        val index: Long,
        val current: Int,
        val previous: Int,
    ) {
        fun at(index: Long): Count =
            when (index) {
                this.index -> this
                this.index + 1 -> Count(index, 0, current)
                else -> Count(index, 0, 0)
            }

        fun plusOne(): Count = copy(current = current + 1)

        fun waitFor(
            limit: Int,
            now: Instant,
            window: Duration,
        ): Duration? {
            val length = window.toMillis()
            val elapsed = now.toEpochMilli() - index * length
            if (previous * (length - elapsed) + (current + 1) * length <=
                limit * length
            ) {
                return null
            }
            val untilFits =
                if (current + 1 > limit) {
                    length - elapsed + ceilDiv(length * (current - limit + 1), current.toLong())
                } else {
                    ceilDiv(length * (previous - limit + 1 + current), previous.toLong()) - elapsed
                }
            return Duration.ofSeconds(ceilDiv(untilFits, MILLIS_PER_SECOND).coerceAtLeast(1))
        }

        companion object {
            val NONE = Count(Long.MIN_VALUE, 0, 0)
        }
    }

    private companion object {
        const val FORGOTTEN_AFTER = 2
        const val MILLIS_PER_SECOND = 1_000L
    }
}
