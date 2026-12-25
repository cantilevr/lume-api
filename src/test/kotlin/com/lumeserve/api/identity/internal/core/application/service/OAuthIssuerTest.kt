package com.lumeserve.api.identity.internal.core.application.service

import com.lumeserve.api.platform.testing.IntegrationTest
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.Arguments.arguments
import org.junit.jupiter.params.provider.MethodSource
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.test.context.assertj.AssertableApplicationContext
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.core.NestedExceptionUtils

@IntegrationTest
class OAuthIssuerTest {
    @ParameterizedTest
    @ValueSource(
        strings = [
            "https://api.lumeserve.com",
            "http://localhost:8080",
            "http://127.0.0.1:8080",
            "http://[::1]:8080",
        ],
    )
    fun `an https URL, or http on a loopback host, is taken`(setting: String) {
        // when
        val issuer = OAuthIssuer(setting, CONNECT_URL)

        // then
        issuer.issuer shouldBe setting
        issuer.resource shouldBe "$setting/mcp"
        issuer.connectUrl shouldBe CONNECT_URL
    }

    @ParameterizedTest
    @ValueSource(strings = [ISSUER, CONNECT_URL_SETTING])
    fun `the API doesn't start without either setting`(missing: String) {
        // given
        val app =
            ApplicationContextRunner()
                .withUserConfiguration(Settings::class.java)
                .withPropertyValues(*valid().filterKeys { it != missing }.toPairs())

        // when
        app.run { context ->
            // then
            context.refuses(missing)
        }
    }

    @ParameterizedTest
    @MethodSource("refused")
    fun `the API doesn't start with a setting that isn't an allowed URL`(
        setting: String,
        value: String,
    ) {
        // given
        val app =
            ApplicationContextRunner()
                .withUserConfiguration(Settings::class.java)
                .withPropertyValues(*(valid() + (setting to value)).toPairs())

        // when
        app.run { context ->
            // then
            context.refuses(setting)
        }
    }

    private fun valid() =
        mapOf(
            ISSUER to "https://api.lumeserve.com",
            CONNECT_URL_SETTING to CONNECT_URL,
        )

    private fun Map<String, String>.toPairs() =
        map { (name, value) -> "$name=$value" }.toTypedArray()

    private fun AssertableApplicationContext.refuses(setting: String) {
        val cause = NestedExceptionUtils.getMostSpecificCause(startupFailure.shouldNotBeNull())
        cause.shouldBeInstanceOf<IllegalArgumentException>()
        cause.message shouldContain setting
    }

    @EnableConfigurationProperties(OAuthIssuer::class)
    class Settings

    companion object {
        const val ISSUER = "lume.oauth.issuer"
        const val CONNECT_URL_SETTING = "lume.oauth.connect-url"
        const val CONNECT_URL = "https://console.lumeserve.com/connect"

        @JvmStatic
        fun refused(): List<Arguments> =
            listOf(
                " ",
                "api.lumeserve.com",
                "/connect",
                "http://api.lumeserve.com",
                "ftp://api.lumeserve.com",
                "https://api.lumeserve.com?x=1",
                "https://api.lumeserve.com#x",
                "https://",
                "http://localhost.lumeserve.com",
            ).flatMap { value ->
                listOf(ISSUER, CONNECT_URL_SETTING).map { arguments(it, value) }
            } +
                listOf(
                    "https://api.lumeserve.com/",
                    "https://api.lumeserve.com/lume",
                    "http://localhost:8080/",
                ).map { arguments(ISSUER, it) }
    }
}
