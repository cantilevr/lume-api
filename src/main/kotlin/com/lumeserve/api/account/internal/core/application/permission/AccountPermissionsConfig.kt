package com.lumeserve.api.account.internal.core.application.permission

import com.lumeserve.api.platform.security.DeclaredPermissions
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration(proxyBeanMethods = false)
class AccountPermissionsConfig {
    @Bean
    fun accountPermissions(): DeclaredPermissions = AccountPermissions
}
