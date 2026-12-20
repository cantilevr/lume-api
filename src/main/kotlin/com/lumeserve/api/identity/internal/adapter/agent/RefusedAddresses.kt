package com.lumeserve.api.identity.internal.adapter.agent

import java.math.BigInteger
import java.net.Inet6Address
import java.net.InetAddress

/**
 * The addresses a client's metadata document is never fetched from (see identity `application.md`).
 * An IPv4-mapped (`::ffff:0:0/96`) or IPv4-compatible address is checked as its IPv4 form.
 */
object RefusedAddresses {
    private const val IPV6_BYTES = 16
    private const val IPV4_AT = 12
    private const val MAPPED_MARK = 0xff.toByte()

    private val ranges =
        listOf(
            "0.0.0.0/8",
            "100.64.0.0/10",
            "192.0.0.0/24",
            "198.18.0.0/15",
            "240.0.0.0/4",
            "fc00::/7",
            "64:ff9b::/96",
            "2002::/16",
            "2001::/32",
        ).map(Range::of)

    fun refuses(address: InetAddress): Boolean {
        val plain = ipv4Of(address) ?: address
        return plain.isAnyLocalAddress ||
            plain.isLoopbackAddress ||
            plain.isSiteLocalAddress ||
            plain.isLinkLocalAddress ||
            plain.isMulticastAddress ||
            ranges.any { it.contains(plain) }
    }

    private fun ipv4Of(address: InetAddress): InetAddress? {
        if (address !is Inet6Address) return null
        val bytes = address.address
        if (bytes.take(IPV4_AT - 2).any { it != 0.toByte() }) return null
        val marks = bytes[IPV4_AT - 2] to bytes[IPV4_AT - 1]
        val mapped = marks == MAPPED_MARK to MAPPED_MARK
        val compatible = marks == 0.toByte() to 0.toByte()
        return if (mapped ||
            compatible
        ) {
            InetAddress.getByAddress(bytes.copyOfRange(IPV4_AT, IPV6_BYTES))
        } else {
            null
        }
    }

    private class Range(
        private val size: Int,
        private val bits: Int,
        private val network: BigInteger,
    ) {
        fun contains(address: InetAddress): Boolean =
            address.address.size == size && prefixOf(address.address, bits) == network

        companion object {
            fun of(cidr: String): Range {
                val (address, bits) = cidr.split("/")
                val bytes = InetAddress.getByName(address).address
                return Range(bytes.size, bits.toInt(), prefixOf(bytes, bits.toInt()))
            }

            private fun prefixOf(
                bytes: ByteArray,
                bits: Int,
            ): BigInteger = BigInteger(1, bytes).shiftRight(bytes.size * Byte.SIZE_BITS - bits)
        }
    }
}
