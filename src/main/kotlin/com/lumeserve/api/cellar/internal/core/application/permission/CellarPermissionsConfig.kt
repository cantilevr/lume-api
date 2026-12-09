package com.lumeserve.api.cellar.internal.core.application.permission

import com.lumeserve.api.platform.security.DeclaredPermissions
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration(proxyBeanMethods = false)
class CellarPermissionsConfig {
    @Bean
    fun cellarPermissions(): DeclaredPermissions = CellarPermissions
}
