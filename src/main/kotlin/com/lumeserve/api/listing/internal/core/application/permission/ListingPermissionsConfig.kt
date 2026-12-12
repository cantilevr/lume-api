package com.lumeserve.api.listing.internal.core.application.permission

import com.lumeserve.api.platform.security.DeclaredPermissions
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration(proxyBeanMethods = false)
class ListingPermissionsConfig {
    @Bean
    fun listingPermissions(): DeclaredPermissions = ListingPermissions
}
