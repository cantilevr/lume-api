package com.lumeserve.api.identity.internal.adapter.agent

import io.kotest.matchers.shouldBe
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.net.Inet6Address
import java.net.InetAddress

class RefusedAddressesTest {
    @ParameterizedTest
    @ValueSource(
        strings = [
            "0.0.0.0",
            "0.255.255.255",
            "10.0.0.0",
            "10.255.255.255",
            "100.64.0.0",
            "100.127.255.255",
            "127.0.0.1",
            "127.255.255.255",
            "169.254.0.0",
            "169.254.169.254",
            "169.254.255.255",
            "172.16.0.0",
            "172.31.255.255",
            "192.0.0.0",
            "192.0.0.255",
            "192.168.0.0",
            "192.168.255.255",
            "198.18.0.0",
            "198.19.255.255",
            "224.0.0.0",
            "239.255.255.255",
            "240.0.0.0",
            "255.255.255.255",
        ],
    )
    fun `a refused IPv4 range is refused, plain, IPv4-mapped and IPv4-compatible`(address: String) {
        // given
        val plain = InetAddress.getByName(address)

        // then
        RefusedAddresses.refuses(plain) shouldBe true
        RefusedAddresses.refuses(mapped(plain)) shouldBe true
        RefusedAddresses.refuses(compatible(plain)) shouldBe true
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "::",
            "::1",
            "fe80::1",
            "febf:ffff::1",
            "fc00::1",
            "fdff:ffff::1",
            "ff02::1",
            "64:ff9b::808:808",
            "2002:808:808::1",
            "2001:0:4136:e378::1",
        ],
    )
    fun `a refused IPv6 range is refused`(address: String) {
        // then
        RefusedAddresses.refuses(InetAddress.getByName(address)) shouldBe true
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "8.8.8.8",
            "1.1.1.1",
            "9.255.255.255",
            "11.0.0.0",
            "100.63.255.255",
            "100.128.0.0",
            "172.15.255.255",
            "172.32.0.0",
            "192.0.1.255",
            "192.0.2.1",
            "192.167.255.255",
            "192.169.0.0",
            "198.17.255.255",
            "198.20.0.0",
            "223.255.255.255",
        ],
    )
    fun `a public IPv4 address passes, plain, IPv4-mapped and IPv4-compatible`(address: String) {
        // given
        val plain = InetAddress.getByName(address)

        // then
        RefusedAddresses.refuses(plain) shouldBe false
        RefusedAddresses.refuses(mapped(plain)) shouldBe false
        RefusedAddresses.refuses(compatible(plain)) shouldBe false
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "2606:4700:4700::1111",
            "2a00:1450:4003:80e::200e",
            "2001:4860:4860::8888",
            "64:ff9c::1",
        ],
    )
    fun `a public IPv6 address passes`(address: String) {
        // then
        RefusedAddresses.refuses(InetAddress.getByName(address)) shouldBe false
    }

    private fun mapped(address: InetAddress): Inet6Address =
        Inet6Address.getByAddress(null, ByteArray(10) + byteArrayOf(-1, -1) + address.address, -1)

    private fun compatible(address: InetAddress): Inet6Address =
        Inet6Address.getByAddress(null, ByteArray(12) + address.address, -1)
}
