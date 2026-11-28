package com.lumeserve.api.platform.web

import com.lumeserve.api.platform.command.Dispatcher
import io.swagger.v3.oas.models.media.StringSchema
import io.swagger.v3.oas.models.security.SecurityRequirement
import io.swagger.v3.oas.models.security.SecurityScheme
import org.springdoc.core.customizers.OpenApiCustomizer
import org.springdoc.core.customizers.OperationCustomizer
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class PermissionsInSpec {
    @Bean
    fun operationPermissions(dispatcher: Dispatcher): OperationCustomizer =
        OperationCustomizer { operation, handler ->
            handler.getMethodAnnotation(Sends::class.java)?.let { sends ->
                val permission =
                    checkNotNull(dispatcher.permissionOf(sends.input.java)) {
                        "${handler.method} sends ${sends.input.qualifiedName}, which no use case takes"
                    }
                operation.addSecurityItem(SecurityRequirement().addList(SESSION, permission.key))
            }
            operation
        }

    @Bean
    fun permissionSchema(dispatcher: Dispatcher): OpenApiCustomizer =
        OpenApiCustomizer { openApi ->
            openApi.components
                .addSecuritySchemes(SESSION, sessionScheme())
                .addSchemas(
                    PERMISSION,
                    StringSchema()._enum(dispatcher.permissions.map { it.key }.sorted()),
                )
        }

    private fun sessionScheme(): SecurityScheme =
        SecurityScheme()
            .type(SecurityScheme.Type.APIKEY)
            .`in`(SecurityScheme.In.COOKIE)
            .name(SESSION_COOKIE)

    private companion object {
        const val SESSION = "session"
        const val SESSION_COOKIE = "lume_session"
        const val PERMISSION = "Permission"
    }
}
