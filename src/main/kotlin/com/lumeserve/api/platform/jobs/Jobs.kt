package com.lumeserve.api.platform.jobs

import com.lumeserve.api.platform.observability.LogContext
import com.lumeserve.api.platform.observability.LogField
import com.lumeserve.api.platform.observability.withField
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.security.SystemActor
import io.micrometer.core.instrument.Gauge
import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.core.instrument.Timer
import io.micrometer.tracing.Tracer
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock
import org.aspectj.lang.ProceedingJoinPoint
import org.aspectj.lang.annotation.Around
import org.aspectj.lang.annotation.Aspect
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.ListableBeanFactory
import org.springframework.beans.factory.SmartInitializingSingleton
import org.springframework.core.annotation.AnnotatedElementUtils
import org.springframework.core.annotation.Order
import org.springframework.core.env.Environment
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.util.ClassUtils
import org.springframework.util.ReflectionUtils
import java.lang.reflect.Method
import java.time.Clock
import java.util.concurrent.atomic.AtomicLong

@Aspect
@Component
@Order(JobsOrder.RUN)
class Jobs(
    private val clock: Clock,
    private val meters: MeterRegistry,
    private val beans: ListableBeanFactory,
    private val tracer: Tracer,
    environment: Environment,
) : SmartInitializingSingleton {
    private val log = LoggerFactory.getLogger(Jobs::class.java)
    private val interval = JobInterval(environment)

    @Volatile private var lastSuccess: Map<String, AtomicLong> = emptyMap()

    override fun afterSingletonsInstantiated() {
        val methods = jobMethods()
        val unlocked = methods.filter { it.schedules.isNotEmpty() && it.lock == null }
        check(unlocked.isEmpty()) {
            "Every @Scheduled method needs @SchedulerLock, or it runs on every pod: " +
                unlocked.joinToString { "${it.method.declaringClass.name}.${it.method.name}" }
        }
        val unplain = methods.mapNotNull { it.lock?.name }.filter { "\${" in it || "#{" in it }
        check(unplain.isEmpty()) {
            "A job's lock name is a plain string, the same in its lock and its metrics: " +
                unplain.joinToString()
        }
        val startedAt = clock.instant().epochSecond
        lastSuccess =
            methods.mapNotNull { it.lock?.name }.toSet().associateWith { AtomicLong(startedAt) }
        lastSuccess.forEach { (job, at) ->
            Gauge
                .builder("lume.job.last_success", at) { it.get().toDouble() }
                .tag("job", job)
                .baseUnit("seconds")
                .register(meters)
        }
        registerIntervals(methods)
    }

    private fun registerIntervals(methods: List<JobMethod>) {
        val now = clock.instant()
        methods
            .mapNotNull { method -> method.lock?.let { it.name to method.schedules } }
            .groupBy({ it.first }, { it.second })
            .mapNotNull { (job, schedules) ->
                interval.of(schedules.flatten(), now)?.let { job to it }
            }.forEach { (job, every) ->
                Gauge
                    .builder("lume.job.interval") { every.toMillis() / MILLIS_PER_SECOND }
                    .tag("job", job)
                    .baseUnit("seconds")
                    .register(meters)
            }
    }

    @Around("@annotation(lock)")
    fun run(
        call: ProceedingJoinPoint,
        lock: SchedulerLock,
    ): Any? {
        val span =
            tracer
                .spanBuilder()
                .setNoParent()
                .name(lock.name)
                .start()
        return try {
            tracer.withSpan(span).use {
                LogContext.with(mapOf(LogField.ACTOR to SystemActor, LogField.JOB to lock.name)) {
                    measured(call, lock.name)
                }
            }
        } finally {
            span.end()
        }
    }

    private fun measured(
        call: ProceedingJoinPoint,
        job: String,
    ): Any? {
        val success = lastSuccess.getValue(job)
        val sample = Timer.start(meters)
        val started = System.nanoTime()
        var outcome = FAILED
        val result =
            try {
                runCatching {
                    CurrentCall(
                        SystemActor,
                        null,
                        clock.instant(),
                        job = job,
                    ).around { call.proceed() }
                }.onFailure { failed(job, it, started) }
                    .getOrThrow()
                    .also { outcome = DONE }
            } finally {
                sample.stop(
                    Timer
                        .builder("lume.job.run")
                        .tag("job", job)
                        .tag("outcome", outcome)
                        .register(meters),
                )
            }
        success.set(clock.instant().epochSecond)
        done(job, result as? Int, started)
        return result
    }

    private fun done(
        job: String,
        count: Int?,
        started: Long,
    ) {
        log
            .atInfo()
            .addKeyValue("outcome", DONE)
            .withField("count", count)
            .addKeyValue("duration_ms", millisSince(started))
            .log("Job {} done", job)
    }

    private fun failed(
        job: String,
        failure: Throwable,
        started: Long,
    ) {
        tracer.currentSpan()?.error(failure)
        LoggedFailures.remember(failure)
        log
            .atError()
            .setCause(failure)
            .addKeyValue("outcome", FAILED)
            .addKeyValue("duration_ms", millisSince(started))
            .log("Job {} failed", job)
    }

    private fun millisSince(started: Long): Long = (System.nanoTime() - started) / NANOS_PER_MILLI

    private fun jobMethods(): List<JobMethod> =
        beans.beanDefinitionNames
            .mapNotNull { beans.getType(it, false) }
            .flatMap {
                ReflectionUtils
                    .getUniqueDeclaredMethods(
                        ClassUtils.getUserClass(it),
                    ).asList()
            }.map {
                JobMethod(
                    it,
                    AnnotatedElementUtils
                        .findMergedRepeatableAnnotations(it, Scheduled::class.java),
                    AnnotatedElementUtils.findMergedAnnotation(it, SchedulerLock::class.java),
                )
            }.filter { it.schedules.isNotEmpty() || it.lock != null }

    private data class JobMethod(
        val method: Method,
        val schedules: Set<Scheduled>,
        val lock: SchedulerLock?,
    )

    private companion object {
        const val DONE = "done"
        const val FAILED = "failed"
        const val NANOS_PER_MILLI = 1_000_000L
        const val MILLIS_PER_SECOND = 1_000.0
    }
}
