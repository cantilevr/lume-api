package com.lumeserve.api.platform.web

import com.lumeserve.api.platform.error.ErrorCode
import com.lumeserve.api.platform.error.FieldError
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.error.PlatformErrors
import tools.jackson.core.JacksonException
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.KotlinModule
import tools.jackson.module.kotlin.readValue
import java.util.Base64
import java.util.UUID

@JvmInline
value class Cursor(
    val value: String,
) {
    fun decode(
        sort: String,
        filters: Map<String, String>,
        sortValues: Int,
    ): Position {
        val content = contentOrNull() ?: throw invalid()
        val matches =
            content.sort == sort && content.filters == filters && content.values.size == sortValues
        if (!matches) throw invalid()
        return Position(content.values, content.id)
    }

    override fun toString() = "Cursor(***)"

    private fun contentOrNull(): Content? =
        try {
            JSON.readValue<Content>(Base64.getUrlDecoder().decode(value))
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: JacksonException) {
            null
        }

    data class Position(
        val sortValues: List<String?>,
        val id: UUID,
    )

    private data class Content(
        val sort: String,
        val filters: Map<String, String>,
        val values: List<String?>,
        val id: UUID,
    )

    companion object {
        private val JSON = JsonMapper.builder().addModule(KotlinModule.Builder().build()).build()

        fun encode(
            sort: String,
            filters: Map<String, String>,
            sortValues: List<String?>,
            id: UUID,
        ): Cursor =
            Cursor(
                Base64
                    .getUrlEncoder()
                    .withoutPadding()
                    .encodeToString(JSON.writeValueAsBytes(Content(sort, filters, sortValues, id))),
            )

        private fun invalid() =
            Invalid(listOf(FieldError("after", ErrorCode(PlatformErrors.PAGING_CURSOR_INVALID))))
    }
}
