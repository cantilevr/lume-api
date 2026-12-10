package com.lumeserve.api.cellar.internal.core.application.command

import com.lumeserve.api.platform.error.Invalid

object ListingFields {
    private const val DESCRIPTION = "description"
    private const val NOTES = "notes"

    fun onRequest(invalid: Invalid): Invalid =
        Invalid(invalid.errors.map { it.copy(field = fieldOf(it.field)) })

    private fun fieldOf(field: String): String =
        when {
            field == DESCRIPTION -> NOTES
            field.startsWith("$DESCRIPTION.") -> NOTES + field.removePrefix(DESCRIPTION)
            else -> field
        }
}
