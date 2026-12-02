package com.lumeserve.api.platform.web

import com.lumeserve.api.platform.command.UseCaseRoutes
import com.lumeserve.api.platform.security.AdminActor
import com.lumeserve.api.platform.security.AdminCalls
import com.lumeserve.api.platform.security.Permission
import com.lumeserve.api.platform.security.PermissionCatalogue
import io.swagger.v3.oas.models.media.StringSchema
import org.springdoc.core.customizers.OpenApiCustomizer
import org.springdoc.core.models.GroupedOpenApi
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class SpecGroups {
    @Bean
    fun publicSpec(
        routes: UseCaseRoutes,
        catalogue: PermissionCatalogue,
    ): GroupedOpenApi =
        GroupedOpenApi
            .builder()
            .group(PUBLIC)
            .pathsToExclude(AdminCalls.PATHS)
            .addOpenApiCustomizer(permissions(routes.permissions - catalogue.own(AdminActor)))
            .build()

    @Bean
    fun adminSpec(
        routes: UseCaseRoutes,
        catalogue: PermissionCatalogue,
    ): GroupedOpenApi =
        GroupedOpenApi
            .builder()
            .group(ADMIN)
            .pathsToMatch(AdminCalls.PATHS)
            .addOpenApiCustomizer(
                permissions(routes.permissions.intersect(catalogue.own(AdminActor))),
            ).build()

    private fun permissions(permissions: Set<Permission>): OpenApiCustomizer =
        OpenApiCustomizer { openApi ->
            openApi.components.addSchemas(
                PERMISSION,
                StringSchema()._enum(permissions.map { it.key }.sorted()),
            )
        }

    companion object {
        const val PUBLIC = "public"
        const val ADMIN = "admin"
        private const val PERMISSION = "Permission"
    }
}
