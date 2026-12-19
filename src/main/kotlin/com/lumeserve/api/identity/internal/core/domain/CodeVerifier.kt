package com.lumeserve.api.identity.internal.core.domain

import com.lumeserve.api.identity.internal.core.domain.error.IdentityErrors
import com.lumeserve.api.shared.InvalidValue

@JvmInline
value class CodeVerifier private constructor(
    val value: String,
) {
    override fun toString() = "CodeVerifier(***)"

    companion object {
        private val FORM = Regex("[A-Za-z0-9._~-]{43,128}")

        fun of(raw: String?): CodeVerifier {
            if (raw == null || !FORM.matches(raw)) {
                throw InvalidValue(
                    IdentityErrors.OAUTH_REQUEST_INVALID,
                    mapOf("parameter" to "code_verifier"),
                )
            }
            return CodeVerifier(raw)
        }
    }
}
