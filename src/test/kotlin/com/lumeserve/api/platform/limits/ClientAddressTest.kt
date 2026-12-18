package com.lumeserve.api.platform.limits

import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockHttpServletRequest

class ClientAddressTest {
    @Test
    fun `an IPv4 address counts alone`() {
        addressOf("198.51.100.7") shouldBe "198.51.100.7"
    }

    @Test
    fun `an IPv6 address counts by its 64 bit prefix`() {
        addressOf("2001:db8:1:2:aaaa:bbbb:cccc:dddd") shouldBe "2001:db8:1:2:0:0:0:0/64"
        addressOf("2001:db8:1:2::1") shouldBe "2001:db8:1:2:0:0:0:0/64"
    }

    @Test
    fun `a header that isn't an address counts as its text`() {
        addressOf("not.an.address") shouldBe "not.an.address"
    }

    @Test
    fun `a request without the header has no address`() {
        ClientAddress.of(MockHttpServletRequest()).shouldBeNull()
    }

    private fun addressOf(header: String): String? =
        ClientAddress.of(MockHttpServletRequest().apply { addHeader("CF-Connecting-IP", header) })
}
