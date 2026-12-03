package com.lumeserve.api.identity.internal.core.application.permission

import com.lumeserve.api.platform.security.DeclaredPermissions
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration(proxyBeanMethods = false)
class IdentityPermissionsConfig {
    @Bean
    fun identityPermissions(): DeclaredPermissions = IdentityPermissions
}
