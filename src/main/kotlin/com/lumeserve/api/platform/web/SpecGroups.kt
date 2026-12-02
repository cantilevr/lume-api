package com.lumeserve.api.platform.web

import org.springdoc.core.models.GroupedOpenApi
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class SpecGroups {
    @Bean
    fun publicSpec(): GroupedOpenApi =
        GroupedOpenApi
            .builder()
            .group(PUBLIC)
            .pathsToExclude(ADMIN_PATHS)
            .build()

    @Bean
    fun adminSpec(): GroupedOpenApi =
        GroupedOpenApi
            .builder()
            .group(ADMIN)
            .pathsToMatch(ADMIN_PATHS)
            .build()

    companion object {
        const val PUBLIC = "public"
        const val ADMIN = "admin"
        const val ADMIN_PREFIX = "/admin/"
        private const val ADMIN_PATHS = "/admin/**"
    }
}
