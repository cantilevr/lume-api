package com.lumeserve.api.platform.web

import com.lumeserve.api.platform.error.PlatformErrors
import io.swagger.v3.oas.models.Components
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.info.Info
import io.swagger.v3.oas.models.media.ArraySchema
import io.swagger.v3.oas.models.media.Content
import io.swagger.v3.oas.models.media.IntegerSchema
import io.swagger.v3.oas.models.media.MediaType
import io.swagger.v3.oas.models.media.ObjectSchema
import io.swagger.v3.oas.models.media.Schema
import io.swagger.v3.oas.models.media.StringSchema
import io.swagger.v3.oas.models.responses.ApiResponse
import io.swagger.v3.oas.models.servers.Server
import org.springdoc.core.customizers.GlobalOperationCustomizer
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class OpenApiConfig {
    @Bean
    fun openApi(): OpenAPI =
        OpenAPI()
            .info(Info().title("lume API").version(VERSION))
            .servers(listOf(Server().url("https://api.lumeserve.com")))
            .components(
                Components()
                    .addSchemas("FieldError", fieldError())
                    .addSchemas("Problem", problem()),
            )

    @Bean
    fun refusals(): GlobalOperationCustomizer =
        GlobalOperationCustomizer { operation, handler ->
            val declared =
                handler
                    .getMethodAnnotation(
                        Refuses::class.java,
                    )?.codes
                    .orEmpty()
                    .toList()
            val codes = (declared + PlatformErrors.all).distinct()
            operation.responses.addApiResponse("default", refusalResponse(codes))
            operation
        }

    private fun refusalResponse(codes: List<String>): ApiResponse {
        val schema =
            Schema<Any>().allOf(
                listOf(
                    Schema<Any>().`$ref`("#/components/schemas/Problem"),
                    ObjectSchema().addProperty("code", StringSchema()._enum(codes)),
                ),
            )
        return ApiResponse()
            .description("Refused")
            .content(Content().addMediaType(PROBLEM_JSON, MediaType().schema(schema)))
    }

    private fun fieldError(): Schema<Any> =
        ObjectSchema()
            .addProperty("field", StringSchema())
            .addProperty("code", StringSchema())
            .addProperty("params", ObjectSchema())
            .required(listOf("field", "code", "params")) as Schema<Any>

    private fun problem(): Schema<Any> =
        ObjectSchema()
            .addProperty("type", StringSchema())
            .addProperty("title", StringSchema())
            .addProperty("status", IntegerSchema())
            .addProperty("code", StringSchema())
            .addProperty("params", ObjectSchema())
            .addProperty(
                "errors",
                ArraySchema().items(Schema<Any>().`$ref`("#/components/schemas/FieldError")),
            ).required(listOf("status", "code", "params")) as Schema<Any>

    companion object {
        const val VERSION = "0.0.0"
        private const val PROBLEM_JSON = "application/problem+json"
    }
}
