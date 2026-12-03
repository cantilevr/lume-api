package com.lumeserve.api.identity.internal.adapter.security

import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Test
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.core.NestedExceptionUtils

class AllowedOriginTest {
    @Test
    fun `the API doesn't start without the setting`() {
        // given
        val app = ApplicationContextRunner().withUserConfiguration(Settings::class.java)

        // when
        app.run { context ->
            // then
            val cause =
                NestedExceptionUtils.getMostSpecificCause(
                    context.startupFailure.shouldNotBeNull(),
                )
            cause.shouldBeInstanceOf<IllegalArgumentException>()
            cause.message shouldContain "lume.web.allowed-origin"
        }
    }

    @EnableConfigurationProperties(AllowedOrigin::class)
    class Settings
}
