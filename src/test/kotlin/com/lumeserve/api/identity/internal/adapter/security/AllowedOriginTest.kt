package com.lumeserve.api.identity.internal.adapter.security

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
    @ValueSource(strings = ["https://app.lumeserve.com", "http://localhost:5173"])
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
            "app.lumeserve.com",
            "https://app.lumeserve.com/",
            "https://app.lumeserve.com/sign-in",
            "https://app.lumeserve.com,https://other.lumeserve.com",
            "ftp://app.lumeserve.com",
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
    }

    @EnableConfigurationProperties(AllowedOrigin::class)
    class Settings

    private companion object {
        const val SETTING = "lume.web.allowed-origin"
    }
}
