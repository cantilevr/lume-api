package com.lumeserve.api.identity.internal.adapter.agent

import org.apache.hc.client5.http.DnsResolver
import java.net.InetAddress
import java.net.UnknownHostException

/**
 * Resolves a host once and answers its addresses only when none is refused, so the connection
 * dials an address that was checked, and a second DNS answer can't change it.
 */
class CheckedDns(
    private val resolve: (String) -> List<InetAddress> = { InetAddress.getAllByName(it).toList() },
    private val refuses: (InetAddress) -> Boolean = RefusedAddresses::refuses,
) : DnsResolver {
    override fun resolve(host: String): Array<InetAddress> {
        val addresses = resolve.invoke(host)
        if (addresses.isEmpty() || addresses.any(refuses)) {
            throw UnknownHostException("$host answers an address that isn't fetched")
        }
        return addresses.toTypedArray()
    }

    override fun resolveCanonicalHostname(host: String): String = host
}
