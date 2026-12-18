package com.lumeserve.api.platform.limits

import jakarta.servlet.http.HttpServletRequest
import java.net.Inet6Address
import java.net.InetAddress

object ClientAddress {
    private const val HEADER = "CF-Connecting-IP"
    private const val PREFIX_BYTES = 8

    fun of(request: HttpServletRequest): String? = request.getHeader(HEADER)?.let(::keyOf)

    private fun keyOf(header: String): String {
        val address =
            try {
                InetAddress.ofLiteral(header.trim())
            } catch (_: IllegalArgumentException) {
                return header
            }
        return when (address) {
            is Inet6Address -> prefixOf(address)
            else -> address.hostAddress
        }
    }

    private fun prefixOf(address: Inet6Address): String {
        val prefix = address.address.copyOf().also { it.fill(0, PREFIX_BYTES, it.size) }
        return InetAddress.getByAddress(prefix).hostAddress + "/64"
    }
}
