package com.lumeserve.api.platform.limits

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class LimitSettingsTest {
    @Test
    fun `unset, a person may make 600 requests a minute and an address 120`() {
        val settings = LimitSettings()

        settings.limitOf(LimitRule.PEOPLE) shouldBe 600
        settings.limitOf(LimitRule.ANONYMOUS) shouldBe 120
    }
}
