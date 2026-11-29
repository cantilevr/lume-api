package com.lumeserve.api.platform.jobs

import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.security.SystemActor
import io.micrometer.core.instrument.Gauge
import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.core.instrument.Timer
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock
import org.springframework.beans.factory.ListableBeanFactory
import org.springframework.beans.factory.SmartInitializingSingleton
import org.springframework.core.annotation.AnnotatedElementUtils
import org.springframework.stereotype.Component
import org.springframework.util.ClassUtils
import org.springframework.util.ReflectionUtils
import java.time.Clock
import java.util.concurrent.atomic.AtomicLong

@Component
class Jobs(
    private val clock: Clock,
    private val meters: MeterRegistry,
    private val beans: ListableBeanFactory,
) : SmartInitializingSingleton {
    private var lastSuccess: Map<String, AtomicLong> = emptyMap()

    override fun afterSingletonsInstantiated() {
        val startedAt = clock.instant().epochSecond
        lastSuccess = lockNames().associateWith { AtomicLong(startedAt) }
        lastSuccess.forEach { (job, at) ->
            Gauge
                .builder("lume.job.last_success", at) { it.get().toDouble() }
                .tag("job", job)
                .baseUnit("seconds")
                .register(meters)
        }
    }

    fun run(
        name: String,
        block: () -> Unit,
    ) {
        val success = checkNotNull(lastSuccess[name]) { "No @SchedulerLock is named $name" }
        val sample = Timer.start(meters)
        var outcome = FAILED
        try {
            CurrentCall(SystemActor, null, clock.instant()).around(block)
            outcome = DONE
        } finally {
            sample.stop(
                Timer
                    .builder(
                        "lume.job.run",
                    ).tag("job", name)
                    .tag("outcome", outcome)
                    .register(meters),
            )
        }
        success.set(clock.instant().epochSecond)
    }

    private fun lockNames(): Set<String> =
        beans.beanDefinitionNames
            .mapNotNull { beans.getType(it, false) }
            .flatMap {
                ReflectionUtils
                    .getUniqueDeclaredMethods(
                        ClassUtils.getUserClass(it),
                    ).asList()
            }.mapNotNull {
                AnnotatedElementUtils
                    .findMergedAnnotation(
                        it,
                        SchedulerLock::class.java,
                    )?.name
            }.toSet()

    private companion object {
        const val DONE = "done"
        const val FAILED = "failed"
    }
}
