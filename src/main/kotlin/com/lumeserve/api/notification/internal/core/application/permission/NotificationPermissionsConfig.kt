package com.lumeserve.api.notification.internal.core.application.permission

import com.lumeserve.api.platform.security.DeclaredPermissions
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration(proxyBeanMethods = false)
class NotificationPermissionsConfig {
    @Bean
    fun notificationPermissions(): DeclaredPermissions = NotificationPermissions
}
