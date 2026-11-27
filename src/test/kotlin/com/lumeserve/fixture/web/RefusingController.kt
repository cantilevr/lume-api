package com.lumeserve.fixture.web

import com.lumeserve.api.platform.error.Conflict
import com.lumeserve.api.platform.error.ErrorCode
import com.lumeserve.api.platform.error.FieldError
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.error.NotAllowed
import com.lumeserve.api.platform.error.NotFound
import com.lumeserve.api.platform.error.Refused
import com.lumeserve.api.platform.error.SharedErrors
import com.lumeserve.api.platform.error.TryLater
import com.lumeserve.api.platform.web.Refuses
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController
import java.time.Duration
import java.time.Instant
import java.util.UUID

@RestController
class RefusingController {
    @GetMapping("/fixture/refused")
    @Refuses(THING_TOO_LONG)
    fun refused(): Nothing = throw Refused(THING_TOO_LONG, mapOf("max" to 80))

    @GetMapping("/fixture/invalid")
    fun invalid(): Nothing =
        throw Invalid(listOf(FieldError("name", ErrorCode(THING_TOO_LONG), mapOf("max" to 80))))

    @GetMapping("/fixture/not-found")
    fun notFound(): Nothing = throw NotFound("fixture.thing.not_found")

    @GetMapping("/fixture/not-allowed")
    fun notAllowed(): Nothing = throw NotAllowed(SharedErrors.ACCESS_DENIED)

    @GetMapping("/fixture/conflict")
    fun conflict(): Nothing =
        throw Conflict(SharedErrors.COMMAND_IN_PROGRESS, retryAfter = Duration.ofMillis(1500))

    @GetMapping("/fixture/stale")
    fun stale(): Nothing = throw Conflict(SharedErrors.CONFLICT_STALE)

    @GetMapping("/fixture/too-many")
    fun tooMany(): Nothing = throw TryLater("fixture.link.too_soon", Duration.ofSeconds(60))

    @GetMapping("/fixture/unavailable")
    fun unavailable(): Nothing =
        throw TryLater(SharedErrors.SERVER_UNAVAILABLE, Duration.ofSeconds(5))

    @GetMapping("/fixture/boom")
    fun boom(): Nothing = error("a secret detail")

    @GetMapping("/fixture/things/{id}")
    fun thing(
        @PathVariable id: UUID,
    ): Thing = Thing(ThingId(id), Instant.parse("2026-11-25T14:03:00Z"), null, 1)

    @PostMapping("/fixture/things")
    fun echo(
        @RequestBody thing: Thing,
    ): Thing = thing

    companion object {
        const val THING_TOO_LONG = "fixture.thing.too_long"
    }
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
