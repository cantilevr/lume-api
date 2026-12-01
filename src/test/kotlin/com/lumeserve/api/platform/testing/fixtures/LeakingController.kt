package com.lumeserve.api.platform.testing.fixtures

import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.error.TryLater
import org.slf4j.LoggerFactory
import org.springframework.boot.test.context.TestComponent
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RestController
import java.time.Duration

@RestController
@TestComponent
class LeakingController {
    private val log = LoggerFactory.getLogger(LeakingController::class.java)

    @GetMapping("/fixture/leak/{marker}")
    fun leak(
        @PathVariable marker: String,
    ): Nothing {
        log.info("Saw {} and {} for {}", EMAIL, PHONE, marker)
        error("Key (email)=($EMAIL) with phone $PHONE already exists, $marker")
    }

    @GetMapping("/fixture/busy")
    fun busy(): Nothing = throw TryLater(PlatformErrors.SERVER_UNAVAILABLE, Duration.ofSeconds(5))

    companion object {
        const val EMAIL = "ana.silva@example.com"
        const val PHONE = "+351 912 345 678"
        const val PHONE_DIGITS = "912 345 678"
    }
}
