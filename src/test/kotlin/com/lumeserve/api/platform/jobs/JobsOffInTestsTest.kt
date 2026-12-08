package com.lumeserve.api.platform.jobs

import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.TestClock
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldNotBeEmpty
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.ListableBeanFactory
import org.springframework.core.annotation.AnnotatedElementUtils
import org.springframework.scheduling.config.ScheduledTaskHolder
import org.springframework.util.ClassUtils
import org.springframework.util.ReflectionUtils

class JobsOffInTestsTest(
    dispatcher: Dispatcher,
    clock: TestClock,
    private val schedulers: List<ScheduledTaskHolder>,
    private val beans: ListableBeanFactory,
) : UseCaseTest(dispatcher, clock) {
    @Test
    fun `no job is scheduled while the tests run`() {
        // given
        val jobs = jobMethods()

        // when
        val scheduled = schedulers.flatMap { it.scheduledTasks }.map { it.task.toString() }

        // then
        jobs.shouldNotBeEmpty()
        scheduled.filter { it in jobs }.shouldBeEmpty()
    }

    private fun jobMethods(): Set<String> =
        beans.beanDefinitionNames
            .mapNotNull { beans.getType(it, false) }
            .flatMap {
                ReflectionUtils
                    .getUniqueDeclaredMethods(
                        ClassUtils.getUserClass(it),
                    ).asList()
            }.filter { AnnotatedElementUtils.hasAnnotation(it, SchedulerLock::class.java) }
            .map { "${it.declaringClass.name}.${it.name}" }
            .toSet()
}
