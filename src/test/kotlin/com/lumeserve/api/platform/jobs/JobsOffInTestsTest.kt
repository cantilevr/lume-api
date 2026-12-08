package com.lumeserve.api.platform.jobs

import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.TestClock
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.maps.shouldNotBeEmpty
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.ListableBeanFactory
import org.springframework.core.annotation.AnnotatedElementUtils
import org.springframework.core.env.Environment
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.util.ClassUtils
import org.springframework.util.ReflectionUtils

class JobsOffInTestsTest(
    dispatcher: Dispatcher,
    private val clock: TestClock,
    private val beans: ListableBeanFactory,
    private val environment: Environment,
) : UseCaseTest(dispatcher, clock) {
    @Test
    fun `no job is scheduled while the tests run`() {
        // given
        val jobs = scheduledJobs()

        // when
        val running = jobs.filterValues { JobInterval(environment).of(it, clock.instant()) != null }

        // then
        jobs.shouldNotBeEmpty()
        running.keys.shouldBeEmpty()
    }

    private fun scheduledJobs(): Map<String, Set<Scheduled>> =
        beans.beanDefinitionNames
            .mapNotNull { beans.getType(it, false) }
            .flatMap {
                ReflectionUtils
                    .getUniqueDeclaredMethods(
                        ClassUtils.getUserClass(it),
                    ).asList()
            }.filter { AnnotatedElementUtils.hasAnnotation(it, SchedulerLock::class.java) }
            .associate {
                "${it.declaringClass.simpleName}.${it.name}" to
                    AnnotatedElementUtils.findMergedRepeatableAnnotations(it, Scheduled::class.java)
            }.filterValues { it.isNotEmpty() }
}
