package com.lumeserve.api.platform.limits

import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockHttpServletRequest

class ClientAddressTest {
    @Test
    fun `an IPv4 address counts alone`() {
        // when
        val address = addressOf("198.51.100.7")

        // then
        address shouldBe "198.51.100.7"
    }

    @Test
    fun `an IPv6 address counts by its 64 bit prefix`() {
        // when
        val long = addressOf("2001:db8:1:2:aaaa:bbbb:cccc:dddd")
        val short = addressOf("2001:db8:1:2::1")

        // then
        long shouldBe "2001:db8:1:2:0:0:0:0/64"
        short shouldBe "2001:db8:1:2:0:0:0:0/64"
    }

    @Test
    fun `a header that isn't an address counts as its text`() {
        // when
        val address = addressOf("not.an.address")

        // then
        address shouldBe "not.an.address"
    }

    @Test
    fun `a request without the header has no address`() {
        // when
        val address = ClientAddress.of(MockHttpServletRequest())

        // then
        address.shouldBeNull()
    }

    private fun addressOf(header: String): String? =
        ClientAddress.of(MockHttpServletRequest().apply { addHeader("CF-Connecting-IP", header) })
}
