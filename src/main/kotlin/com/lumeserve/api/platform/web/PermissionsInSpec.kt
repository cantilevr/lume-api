package com.lumeserve.api.platform.web

import com.lumeserve.api.platform.command.UseCaseRoutes
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.media.StringSchema
import io.swagger.v3.oas.models.security.SecurityRequirement
import io.swagger.v3.oas.models.security.SecurityScheme
import org.springdoc.core.customizers.GlobalOpenApiCustomizer
import org.springdoc.core.customizers.GlobalOperationCustomizer
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.annotation.AnnotatedElementUtils
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.method.HandlerMethod

@Configuration
class PermissionsInSpec {
    @Bean
    fun operationPermissions(routes: UseCaseRoutes): GlobalOperationCustomizer =
        GlobalOperationCustomizer { operation, handler ->
            handler.getMethodAnnotation(Sends::class.java)?.let { sends ->
                val permission =
                    checkNotNull(routes.permissionOf(sends.input.java)) {
                        "${handler.method} sends ${sends.input.qualifiedName}, which no use case takes"
                    }
                operation.addSecurityItem(
                    SecurityRequirement().addList(schemeOf(handler), permission.key),
                )
            }
            operation
        }

    @Bean
    fun permissionSchema(routes: UseCaseRoutes): GlobalOpenApiCustomizer =
        GlobalOpenApiCustomizer { openApi ->
            val used = schemesUsedIn(openApi)
            if (SESSION in used) openApi.components.addSecuritySchemes(SESSION, sessionScheme())
            if (ADMIN_KEY in
                used
            ) {
                openApi.components.addSecuritySchemes(ADMIN_KEY, adminKeyScheme())
            }
            openApi.components.addSchemas(
                PERMISSION,
                StringSchema()._enum(routes.permissions.map { it.key }.sorted()),
            )
        }

    private fun schemeOf(handler: HandlerMethod): String {
        val paths =
            listOfNotNull(
                AnnotatedElementUtils.findMergedAnnotation(
                    handler.beanType,
                    RequestMapping::class.java,
                ),
                AnnotatedElementUtils.findMergedAnnotation(
                    handler.method,
                    RequestMapping::class.java,
                ),
            ).flatMap { it.path.toList() }
        return if (paths.any { it.startsWith(SpecGroups.ADMIN_PREFIX) }) ADMIN_KEY else SESSION
    }

    private fun schemesUsedIn(openApi: OpenAPI): Set<String> =
        openApi.paths
            .orEmpty()
            .values
            .flatMap { it.readOperations() }
            .flatMap { it.security.orEmpty() }
            .flatMap { it.keys }
            .toSet()

    private fun sessionScheme(): SecurityScheme =
        SecurityScheme()
            .type(SecurityScheme.Type.APIKEY)
            .`in`(SecurityScheme.In.COOKIE)
            .name(SESSION_COOKIE)

    private fun adminKeyScheme(): SecurityScheme =
        SecurityScheme()
            .type(SecurityScheme.Type.APIKEY)
            .`in`(SecurityScheme.In.HEADER)
            .name(ADMIN_KEY_HEADER)

    private companion object {
        const val SESSION = "session"
        const val SESSION_COOKIE = "lume_session"
        const val ADMIN_KEY = "adminKey"
        const val ADMIN_KEY_HEADER = "X-Api-Key"
        const val PERMISSION = "Permission"
    }
}
