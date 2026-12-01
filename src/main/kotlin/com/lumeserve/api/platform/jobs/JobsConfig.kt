package com.lumeserve.api.platform.jobs

import net.javacrumbs.shedlock.core.LockProvider
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock
import org.springframework.boot.task.SimpleAsyncTaskSchedulerCustomizer
import org.springframework.boot.task.ThreadPoolTaskSchedulerCustomizer
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.Ordered
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.scheduling.annotation.EnableScheduling
import org.springframework.util.ErrorHandler
import javax.sql.DataSource

@Configuration
@EnableScheduling
@EnableSchedulerLock(
    defaultLockAtMostFor = "PT10M",
    defaultLockAtLeastFor = "PT1M",
    order = JobsOrder.LOCK,
)
class JobsConfig {
    @Bean
    fun lockProvider(dataSource: DataSource): LockProvider =
        JdbcTemplateLockProvider(
            JdbcTemplateLockProvider.Configuration
                .builder()
                .withJdbcTemplate(JdbcTemplate(dataSource))
                .withTableName("platform.shedlock")
                .usingDbTime()
                .build(),
        )

    @Bean
    fun poolSchedulerAlreadyLogged() =
        ThreadPoolTaskSchedulerCustomizer { it.setErrorHandler(LOGGED) }

    @Bean
    fun simpleSchedulerAlreadyLogged() =
        SimpleAsyncTaskSchedulerCustomizer { it.setErrorHandler(LOGGED) }

    private companion object {
        val LOGGED = ErrorHandler { }
    }
}

object JobsOrder {
    const val LOCK = Ordered.HIGHEST_PRECEDENCE + 10
    const val RUN = LOCK + 1
}
