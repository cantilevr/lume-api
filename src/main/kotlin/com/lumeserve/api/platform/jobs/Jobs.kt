package com.lumeserve.api.platform.jobs

import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.security.SystemActor
import io.micrometer.core.instrument.Gauge
import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.core.instrument.Timer
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock
import org.aspectj.lang.ProceedingJoinPoint
import org.aspectj.lang.annotation.Around
import org.aspectj.lang.annotation.Aspect
import org.springframework.beans.factory.ListableBeanFactory
import org.springframework.beans.factory.SmartInitializingSingleton
import org.springframework.core.annotation.AnnotatedElementUtils
import org.springframework.core.annotation.Order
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
) : SmartInitializingSingleton {
    @Volatile private var lastSuccess: Map<String, AtomicLong> = emptyMap()

    override fun afterSingletonsInstantiated() {
        val methods = jobMethods()
        val unlocked = methods.filter { it.isScheduled && it.lock == null }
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
    }

    @Around("@annotation(lock)")
    fun run(
        call: ProceedingJoinPoint,
        lock: SchedulerLock,
    ): Any? {
        val success = lastSuccess.getValue(lock.name)
        val sample = Timer.start(meters)
        var outcome = FAILED
        val result =
            try {
                CurrentCall(SystemActor, null, clock.instant())
                    .around { call.proceed() }
                    .also { outcome = DONE }
            } finally {
                sample.stop(
                    Timer
                        .builder("lume.job.run")
                        .tag("job", lock.name)
                        .tag("outcome", outcome)
                        .register(meters),
                )
            }
        success.set(clock.instant().epochSecond)
        return result
    }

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
                        .findMergedRepeatableAnnotations(it, Scheduled::class.java)
                        .isNotEmpty(),
                    AnnotatedElementUtils.findMergedAnnotation(it, SchedulerLock::class.java),
                )
            }.filter { it.isScheduled || it.lock != null }

    private data class JobMethod(
        val method: Method,
        val isScheduled: Boolean,
        val lock: SchedulerLock?,
    )

    private companion object {
        const val DONE = "done"
        const val FAILED = "failed"
    }
}
