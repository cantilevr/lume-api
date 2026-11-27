package com.lumeserve.api.platform.error

@JvmInline
value class ErrorCode(
    val key: String,
) {
    init {
        require(KEY.matches(key)) { "An error code is lowercase dotted segments: $key" }
    }

    override fun toString() = key

    private companion object {
        val KEY = Regex("""[a-z][a-z_]*(\.[a-z][a-z_]*)+""")
    }
}
