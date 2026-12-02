package com.lumeserve.api.identity.internal.adapter.security

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.test.context.runner.ApplicationContextRunner

class ApiKeyHashTest {
    @Test
    fun `a key matches when its SHA-256 is the setting`() {
        // given
        val hash = ApiKeyHash(HASH)

        // when
        val matches = hash.matches("lume-test-admin-key")

        // then
        matches shouldBe true
    }

    @Test
    fun `a different key doesn't match`() {
        // given
        val hash = ApiKeyHash(HASH)

        // when
        val matches = hash.matches("lume-test-admin-key ")

        // then
        matches shouldBe false
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "",
            "3CFD82B572D4A0782A4CD5DDCA2CD035107762A3859FDF82E66125E14A01F628",
            "3cfd82b572d4a0782a4cd5ddca2cd035107762a3859fdf82e66125e14a01f62",
            "3cfd82b572d4a0782a4cd5ddca2cd035107762a3859fdf82e66125e14a01f6288",
            "lume-test-admin-key",
        ],
    )
    fun `a setting that isn't 64 lowercase hex characters is refused`(setting: String) {
        shouldThrow<IllegalArgumentException> { ApiKeyHash(setting) }
    }

    @Test
    fun `the API doesn't start without the setting`() {
        // given
        val runner = ApplicationContextRunner().withUserConfiguration(Settings::class.java)

        // when
        runner.run { context ->
            // then
            context.startupFailure.shouldNotBeNull()
        }
    }

    @EnableConfigurationProperties(ApiKeyHash::class)
    class Settings

    private companion object {
        const val HASH = "3cfd82b572d4a0782a4cd5ddca2cd035107762a3859fdf82e66125e14a01f628"
    }
}
