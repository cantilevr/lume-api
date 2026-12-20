package com.lumeserve.api.identity.internal.adapter.agent

import org.apache.hc.client5.http.DnsResolver
import java.net.InetAddress
import java.net.UnknownHostException
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** Resolves once and checks every answer, so a second DNS answer can't change what's dialled. */
class CheckedDns(
    private val resolve: (String) -> List<InetAddress> = { InetAddress.getAllByName(it).toList() },
    private val refuses: (InetAddress) -> Boolean = RefusedAddresses::refuses,
    private val timeout: Duration = ClientMetadataConfig.DEADLINE,
) : DnsResolver {
    override fun resolve(host: String): Array<InetAddress> {
        val addresses = lookUp(host)
        if (addresses.any(refuses)) throw RefusedAddress(host)
        return addresses.toTypedArray()
    }

    override fun resolveCanonicalHostname(host: String): String = host

    // A blocking lookup can't be interrupted: it runs on its own thread, left to finish.
    private fun lookUp(host: String): List<InetAddress> =
        try {
            CompletableFuture
                .supplyAsync({ resolve.invoke(host) }, virtualThread)
                .get(timeout.toMillis(), TimeUnit.MILLISECONDS)
        } catch (slow: TimeoutException) {
            throw UnknownHostException(
                "$host isn't resolved within $timeout",
            ).apply { initCause(slow) }
        } catch (failed: ExecutionException) {
            throw UnknownHostException(host).apply { initCause(failed) }
        }

    class RefusedAddress(
        host: String,
    ) : UnknownHostException("$host answers an address that isn't fetched")

    private companion object {
        val virtualThread = Executor { Thread.ofVirtual().start(it) }
    }
}
