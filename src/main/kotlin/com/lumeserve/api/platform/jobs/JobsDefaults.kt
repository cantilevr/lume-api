package com.lumeserve.api.platform.jobs

import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.context.annotation.Bean

@AutoConfiguration
class JobsDefaults {
    @Bean
    @ConditionalOnMissingBean
    fun accountDirectory(): AccountDirectory = NoAccountDirectory()
}
