package com.lumeserve.api.platform.web

import com.lumeserve.api.platform.command.UseCaseRoutes
import com.lumeserve.api.platform.security.AdminCalls
import com.lumeserve.api.platform.security.AnonymousActor
import com.lumeserve.api.platform.security.PermissionCatalogue
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.security.SecurityRequirement
import io.swagger.v3.oas.models.security.SecurityScheme
import org.springdoc.core.customizers.GlobalOpenApiCustomizer
import org.springdoc.core.customizers.GlobalOperationCustomizer
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.annotation.AnnotatedElementUtils
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.method.HandlerMethod
import java.lang.reflect.AnnotatedElement

@Configuration
class PermissionsInSpec {
    @Bean
    fun operationPermissions(
        routes: UseCaseRoutes,
        catalogue: PermissionCatalogue,
    ): GlobalOperationCustomizer =
        GlobalOperationCustomizer { operation, handler ->
            handler.getMethodAnnotation(Sends::class.java)?.let { sends ->
                val permission =
                    checkNotNull(routes.permissionOf(sends.input.java)) {
                        "${handler.method} sends ${sends.input.qualifiedName}, which no use case takes"
                    }
                if (permission in catalogue.own(AnonymousActor)) {
                    operation.addSecurityItem(SecurityRequirement())
                }
                operation.addSecurityItem(
                    SecurityRequirement().addList(schemeOf(handler), permission.key),
                )
            }
            operation
        }

    @Bean
    fun securitySchemes(): GlobalOpenApiCustomizer =
        GlobalOpenApiCustomizer { openApi ->
            val used = schemesUsedIn(openApi)
            if (SESSION in used) openApi.components.addSecuritySchemes(SESSION, sessionScheme())
            if (ADMIN_KEY in
                used
            ) {
                openApi.components.addSecuritySchemes(ADMIN_KEY, adminKeyScheme())
            }
        }

    private fun schemeOf(handler: HandlerMethod): String =
        if (pathsOf(handler).any(AdminCalls::isAdmin)) ADMIN_KEY else SESSION

    private fun pathsOf(handler: HandlerMethod): List<String> {
        val prefixes = mappedPaths(handler.beanType).ifEmpty { listOf("") }
        val suffixes = mappedPaths(handler.method).ifEmpty { listOf("") }
        return prefixes.flatMap { prefix -> suffixes.map { prefix + it } }
    }

    private fun mappedPaths(element: AnnotatedElement): List<String> =
        AnnotatedElementUtils
            .findMergedAnnotation(element, RequestMapping::class.java)
            ?.path
            ?.toList()
            .orEmpty()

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
            .name(AdminCalls.KEY_HEADER)

    private companion object {
        const val SESSION = "session"
        const val SESSION_COOKIE = "lume_session"
        const val ADMIN_KEY = "adminKey"
    }
}
