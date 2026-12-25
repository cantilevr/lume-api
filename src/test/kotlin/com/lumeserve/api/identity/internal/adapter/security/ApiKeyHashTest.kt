package com.lumeserve.api.identity.internal.adapter.security

import com.lumeserve.api.identity.testing.AdminKey
import com.lumeserve.api.platform.testing.IntegrationTest
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.test.context.assertj.AssertableApplicationContext
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.core.NestedExceptionUtils

@IntegrationTest
class ApiKeyHashTest {
    @Nested
    inner class `Matching a key` {
        @Test
        fun `a key matches when its SHA-256 is the setting`() {
            // given
            val hash = ApiKeyHash(AdminKey.HASH)

            // when
            val matches = hash.matches(AdminKey.VALUE)

            // then
            matches shouldBe true
        }

        @Test
        fun `a different key doesn't match`() {
            // given
            val hash = ApiKeyHash(AdminKey.HASH)

            // when
            val matches = hash.matches("${AdminKey.VALUE} ")

            // then
            matches shouldBe false
        }
    }

    @Nested
    inner class `The setting` {
        @ParameterizedTest
        @ValueSource(
            strings = [
                "",
                "3CFD82B572D4A0782A4CD5DDCA2CD035107762A3859FDF82E66125E14A01F628",
                "3cfd82b572d4a0782a4cd5ddca2cd035107762a3859fdf82e66125e14a01f62",
                "3cfd82b572d4a0782a4cd5ddca2cd035107762a3859fdf82e66125e14a01f6288",
                AdminKey.VALUE,
            ],
        )
        fun `a setting that isn't 64 lowercase hex characters is refused`(setting: String) {
            // given
            val made = { ApiKeyHash(setting) }

            // when
            val refusal = shouldThrow<IllegalArgumentException> { made() }

            // then
            refusal.message shouldContain SETTING
        }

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
        fun `the API doesn't start with a malformed setting`() {
            // given
            val app =
                ApplicationContextRunner()
                    .withUserConfiguration(Settings::class.java)
                    .withPropertyValues("$SETTING=${AdminKey.VALUE}")

            // when
            app.run { context ->
                // then
                context.refusesTheSetting()
            }
        }
    }

    private fun AssertableApplicationContext.refusesTheSetting() {
        val cause = NestedExceptionUtils.getMostSpecificCause(startupFailure.shouldNotBeNull())
        cause.shouldBeInstanceOf<IllegalArgumentException>()
        cause.message shouldContain SETTING
    }

    @EnableConfigurationProperties(ApiKeyHash::class)
    class Settings

    private companion object {
        const val SETTING = "lume.admin.api-key-hash"
    }
}
