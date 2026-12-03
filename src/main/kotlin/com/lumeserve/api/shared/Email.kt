package com.lumeserve.api.shared

@JvmInline
value class Email private constructor(
    val value: String,
) {
    override fun toString() = "Email(***)"

    companion object {
        const val MAX = 254
        private val SHAPE = Regex("""[^@\s]+@[^@\s]+\.[^@\s]+""")

        fun of(raw: String?): Email {
            val value = raw.orEmpty().trim().lowercase()
            refusalOf(value)?.let { throw it }
            return Email(value)
        }

        private fun refusalOf(value: String): InvalidValue? =
            when {
                value.isEmpty() -> InvalidValue(SharedErrors.EMAIL_REQUIRED)
                value.length > MAX -> InvalidValue(SharedErrors.EMAIL_TOO_LONG, mapOf("max" to MAX))
                !SHAPE.matches(value) -> InvalidValue(SharedErrors.EMAIL_INVALID)
                else -> null
            }
    }
}
