package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.identity.internal.core.application.view.MeView
import io.swagger.v3.oas.annotations.media.Schema

data class MeResponse(
    val id: String,
    @field:Schema(ref = "#/components/schemas/identity.person.name")
    val name: String,
    @field:Schema(ref = "#/components/schemas/email")
    val email: String,
    @field:Schema(ref = "#/components/schemas/language")
    val language: String,
) {
    companion object {
        fun of(view: MeView) =
            MeResponse(view.id.value.toString(), view.name, view.email.value, view.language.key)
    }
}
