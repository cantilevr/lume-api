package com.lumeserve.api.platform.event

import com.lumeserve.api.platform.jobs.LoggedFailures
import org.springframework.aop.interceptor.AsyncUncaughtExceptionHandler
import org.springframework.beans.factory.support.BeanDefinitionRegistry
import org.springframework.beans.factory.support.BeanDefinitionRegistryPostProcessor
import org.springframework.beans.factory.support.RootBeanDefinition
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.scheduling.annotation.AsyncConfigurer
import org.springframework.scheduling.annotation.EnableAsync
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor

@Configuration
@EnableAsync
class EventsConfig : AsyncConfigurer {
    @Bean(LISTENERS)
    fun listeners(): ThreadPoolTaskExecutor =
        ThreadPoolTaskExecutor().apply {
            corePoolSize = THREADS
            maxPoolSize = THREADS
            setThreadNamePrefix("listener-")
            setWaitForTasksToCompleteOnShutdown(true)
            setAwaitTerminationSeconds(SHUTDOWN_SECONDS)
        }

    override fun getAsyncUncaughtExceptionHandler(): AsyncUncaughtExceptionHandler = LoggedFailures

    companion object {
        const val LISTENERS = "listeners"
        private const val THREADS = 4
        private const val SHUTDOWN_SECONDS = 20
        private const val DATABASE_TYPE = "databaseType"
        private const val DATABASE_TYPE_CLASS =
            "org.springframework.modulith.events.jdbc.DatabaseType"

        @Bean
        @JvmStatic
        fun postgresWithoutConnecting(): BeanDefinitionRegistryPostProcessor =
            BeanDefinitionRegistryPostProcessor { registry: BeanDefinitionRegistry ->
                if (registry.containsBeanDefinition(DATABASE_TYPE)) {
                    val type = Class.forName(DATABASE_TYPE_CLASS)
                    registry.removeBeanDefinition(DATABASE_TYPE)
                    registry.registerBeanDefinition(
                        DATABASE_TYPE,
                        RootBeanDefinition(type).apply {
                            setInstanceSupplier {
                                type.enumConstants.single { it.toString() == "POSTGRES" }
                            }
                        },
                    )
                }
            }
    }
}
