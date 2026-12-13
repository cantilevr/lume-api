package com.lumeserve.api.shelf

import org.junit.jupiter.api.Test
import java.time.Instant
import com.lumeserve.api.platform.command.Command as PlatformCommand

// A comment may name java.time.Instant.

/** So may KDoc: [java.time.Duration]. */
class Shelf(
    val placed: Instant,
) {
    data object Command : PlatformCommand<Unit>

    val pointcut = "@annotation(org.springframework.transaction.annotation.Transactional)"
    val raw = """java.util.UUID"""

    @Test
    fun `in code`() = java.time.Duration.ZERO

    @Test
    fun `the wine's days`() = java.time.Duration.ofDays('a'.code.toLong())

    val result: kotlin.Result<Unit> = Result.success(Unit)
}
