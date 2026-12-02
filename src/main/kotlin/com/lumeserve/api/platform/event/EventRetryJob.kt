package com.lumeserve.api.platform.event

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock
import org.springframework.modulith.events.EventPublication
import org.springframework.modulith.events.FailedEventPublications
import org.springframework.modulith.events.ResubmissionOptions
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.atomic.AtomicInteger

@Component
class EventRetryJob(
    private val failed: FailedEventPublications,
    private val clock: Clock,
) {
    @Scheduled(cron = "\${lume.events.retry-cron:0 * * * * *}")
    @SchedulerLock(name = "retry-events", lockAtLeastFor = "PT30S")
    fun run(): Int? {
        val now = clock.instant()
        val resubmitted = AtomicInteger()
        failed.resubmit(
            ResubmissionOptions
                .defaults()
                .withMinAge(Duration.ZERO)
                .withFilter {
                    isDue(it, now).also { due ->
                        if (due) resubmitted.incrementAndGet()
                    }
                },
        )
        return resubmitted.get()
    }

    companion object {
        private const val DOUBLINGS = 6
        private val LONGEST: Duration = Duration.ofHours(1)

        fun isDue(
            publication: EventPublication,
            now: Instant,
        ): Boolean {
            val last: Instant? = publication.lastResubmissionDate
            val tried = last ?: publication.publicationDate
            return !now.isBefore(tried.plus(waitAfter(failures = publication.completionAttempts)))
        }

        fun waitAfter(failures: Int): Duration =
            Duration.ofMinutes(1L shl (failures - 1).coerceIn(0, DOUBLINGS)).coerceAtMost(LONGEST)
    }
}
