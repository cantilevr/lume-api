package com.lumeserve.api.platform.testing.fixtures

import org.springframework.boot.test.context.TestComponent
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import java.util.UUID

@RestController
@TestComponent
class RefusingController {
    @GetMapping("/fixture/boom")
    fun boom(): Nothing = error("a secret detail")

    @GetMapping("/fixture/things/{id}")
    fun thing(
        @PathVariable id: UUID,
    ): Thing = Thing(ThingId(id), Instant.parse("2026-11-25T14:03:00Z"), null, 1)

    @GetMapping("/fixture/counts")
    fun counted(
        @RequestParam count: Int,
    ): Int = count

    @GetMapping("/fixture/ranges")
    fun ranged(range: QueryRange): Int = range.from

    data class QueryRange(
        val from: Int = 0,
    )

    @PostMapping("/fixture/things")
    fun echo(
        @RequestBody thing: Thing,
    ): Thing = thing
}

@JvmInline
value class ThingId(
    val value: UUID,
)

data class Thing(
    val id: ThingId,
    val madeAt: Instant,
    val displayName: String?,
    val count: Int,
)
