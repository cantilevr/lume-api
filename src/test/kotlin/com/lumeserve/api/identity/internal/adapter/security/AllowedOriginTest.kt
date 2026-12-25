package com.lumeserve.api.identity.internal.adapter.security

import com.lumeserve.api.platform.testing.IntegrationTest
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.test.context.assertj.AssertableApplicationContext
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.core.NestedExceptionUtils

@IntegrationTest
class AllowedOriginTest {
    @Test
    fun `the API doesn't start without the setting`() {
        // given
        val app = ApplicationContextRunner().withUserConfiguration(Settings::class.java)

        // when
        app.run { context ->
            // then
            context.refusesTheSetting()
        }
    }

    @Test
    fun `the API doesn't start with a blank setting`() {
        // given
        val app =
            ApplicationContextRunner()
                .withUserConfiguration(Settings::class.java)
                .withPropertyValues("$SETTING= ")

        // when
        app.run { context ->
            // then
            context.refusesTheSetting()
        }
    }

    @ParameterizedTest
    @ValueSource(strings = ["https://console.lumeserve.com", "http://localhost:5173"])
    fun `one origin is taken`(setting: String) {
        // when
        val origin = AllowedOrigin(setting)

        // then
        origin.value shouldBe setting
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "*",
            "console.lumeserve.com",
            "https://console.lumeserve.com/",
            "https://console.lumeserve.com/sign-in",
            "https://console.lumeserve.com,https://other.lumeserve.com",
            "ftp://console.lumeserve.com",
        ],
    )
    fun `the API doesn't start with anything but one origin`(setting: String) {
        // given
        val app =
            ApplicationContextRunner()
                .withUserConfiguration(Settings::class.java)
                .withPropertyValues("$SETTING=$setting")

        // when
        app.run { context ->
            // then
            context.refusesTheSetting()
        }
    }

    private fun AssertableApplicationContext.refusesTheSetting() {
        val cause = NestedExceptionUtils.getMostSpecificCause(startupFailure.shouldNotBeNull())
        cause.shouldBeInstanceOf<IllegalArgumentException>()
        cause.message shouldContain SETTING
        cause.message shouldContain "https://console.lumeserve.com"
    }

    @EnableConfigurationProperties(AllowedOrigin::class)
    class Settings

    private companion object {
        const val SETTING = "lume.web.allowed-origin"
    }
}
