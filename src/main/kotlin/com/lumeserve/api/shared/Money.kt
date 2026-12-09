package com.lumeserve.api.shared

enum class Currency {
    EUR,
}

@ConsistentCopyVisibility
data class Money private constructor(
    val cents: Long,
    val currency: Currency,
) {
    companion object {
        fun of(
            cents: Long,
            currency: Currency,
        ): Money = Money(cents, currency)

        fun euros(cents: Long): Money = Money(cents, Currency.EUR)
    }
}
