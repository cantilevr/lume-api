package com.lumeserve.api.platform.observability

object PersonalDataMask {
    private const val MASK = "***"
    private val EMAIL =
        Regex("""[^\s@"'<>()\[\]{},;:=]+@[^\s@"'<>()\[\]{},;:=]+\.[^\s@"'<>()\[\]{},;:=]+""")
    private val PHONE =
        Regex("""(?<![\p{L}\p{N}-])(?!\d{4}-\d{2}-\d{2})\+?\d(?:[ .-]?\d){8,14}(?![\p{L}\p{N}-])""")

    fun mask(text: String): String = text.replace(EMAIL, MASK).replace(PHONE, MASK)
}
