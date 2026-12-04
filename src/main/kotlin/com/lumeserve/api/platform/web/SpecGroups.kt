package com.lumeserve.api.platform.web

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
    fun publicSpec(catalogue: PermissionCatalogue): GroupedOpenApi =
        GroupedOpenApi
            .builder()
            .group(PUBLIC)
            .pathsToExclude(AdminCalls.PATHS)
            .addOpenApiCustomizer(
                permissions(
                    catalogue.declared - catalogue.own(AdminActor),
                    heldOutsideAccounts = catalogue.heldOutsideAccounts,
                ),
            ).build()

    @Bean
    fun adminSpec(catalogue: PermissionCatalogue): GroupedOpenApi =
        GroupedOpenApi
            .builder()
            .group(ADMIN)
            .pathsToMatch(AdminCalls.PATHS)
            .addOpenApiCustomizer(permissions(catalogue.own(AdminActor)))
            .build()

    private fun permissions(
        permissions: Set<Permission>,
        heldOutsideAccounts: Set<Permission> = emptySet(),
    ): OpenApiCustomizer =
        OpenApiCustomizer { openApi ->
            val schema = StringSchema()._enum(keysOf(permissions))
            if (heldOutsideAccounts.isNotEmpty()) {
                schema.addExtension(HELD_OUTSIDE_ACCOUNTS, keysOf(heldOutsideAccounts))
            }
            openApi.components.addSchemas(PERMISSION, schema)
        }

    private fun keysOf(permissions: Set<Permission>): List<String> =
        permissions.map { it.key }.sorted()

    companion object {
        const val PUBLIC = "public"
        const val ADMIN = "admin"
        const val HELD_OUTSIDE_ACCOUNTS = "x-held-outside-accounts"
        private const val PERMISSION = "Permission"
    }
}
