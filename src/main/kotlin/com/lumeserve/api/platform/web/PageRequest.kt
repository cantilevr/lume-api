package com.lumeserve.api.platform.web

import com.lumeserve.api.platform.error.Fields
import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.shared.InvalidValue

data class PageRequest(
    val after: Cursor?,
    val limit: Int,
    val count: Boolean,
) {
    init {
        require(limit in MIN_LIMIT..MAX_LIMIT) { "A page holds $MIN_LIMIT to $MAX_LIMIT: $limit" }
    }

    companion object {
        const val MIN_LIMIT = 1
        const val MAX_LIMIT = 200
        const val DEFAULT_LIMIT = 50

        fun of(
            after: String?,
            limit: Int?,
            count: Boolean = false,
        ): PageRequest {
            val fields = Fields()
            val checked = fields.field("limit") { limitOf(limit) }
            fields.orThrow()
            return PageRequest(
                after?.takeIf { it.isNotBlank() }?.let(::Cursor),
                checkNotNull(checked),
                count,
            )
        }

        private fun limitOf(limit: Int?): Int =
            when {
                limit == null -> DEFAULT_LIMIT

                limit in MIN_LIMIT..MAX_LIMIT -> limit

                else -> throw InvalidValue(
                    PlatformErrors.PAGING_LIMIT_INVALID,
                    mapOf("min" to MIN_LIMIT, "max" to MAX_LIMIT),
                )
            }
    }
}
