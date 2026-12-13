package com.lumeserve.api.shelf

import org.junit.jupiter.api.Test
import java.time.Instant
import com.lumeserve.api.platform.command.Command as PlatformCommand

// A comment may name java.time.Instant.

// So may a block comment: java.time.Duration.
class Shelf(
    val placed: Instant,
) {
    data object Command : PlatformCommand<Unit>

    val pointcut = "@annotation(org.springframework.transaction.annotation.Transactional)"
    val raw = """java.util.UUID"""

    @Test
    fun `a name's dots`() = java.time.Duration.ZERO
}
