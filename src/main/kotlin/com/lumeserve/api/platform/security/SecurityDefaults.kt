package com.lumeserve.api.platform.security

import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.context.annotation.Bean

@AutoConfiguration
class SecurityDefaults {
    @Bean
    @ConditionalOnMissingBean
    fun productGate(): ProductGate = NoProductGate()
}
