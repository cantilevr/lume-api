package com.lumeserve.api.identity.internal.core.domain

@JvmInline
value class OAuthTokenValue private constructor(
    val value: String,
) {
    val kind: OAuthTokenKind get() = OAuthTokenKind.entries.first { value.startsWith(it.prefix) }

    val token: Token get() = Token(value.substring(kind.prefix.length))

    fun hash(): TokenHash = token.hash()

    override fun toString() = "OAuthTokenValue(***)"

    companion object {
        fun generate(kind: OAuthTokenKind) = OAuthTokenValue(kind.prefix + Token.generate().value)

        fun parse(raw: String?): OAuthTokenValue? {
            if (raw == null) return null
            val kind =
                OAuthTokenKind.entries.firstOrNull { raw.startsWith(it.prefix) } ?: return null
            return Token.parse(raw.substring(kind.prefix.length))?.let { OAuthTokenValue(raw) }
        }
    }
}
