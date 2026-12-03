package com.lumeserve.api.platform.web

import io.swagger.v3.oas.annotations.media.Schema

data class PageResponse<T>(
    val items: List<T>,
    @field:Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    val next: String?,
    @field:Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    val total: Long?,
) {
    companion object {
        fun <V, T> of(
            page: Page<V>,
            item: (V) -> T,
        ): PageResponse<T> = PageResponse(page.items.map(item), page.next?.value, page.total)
    }
}
