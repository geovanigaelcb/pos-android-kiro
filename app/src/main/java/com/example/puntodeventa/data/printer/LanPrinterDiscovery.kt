package com.example.puntodeventa.data.printer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import kotlin.coroutines.coroutineContext

/** Discovers hosts exposing a TCP printer port on the active private IPv4 /24 subnet. */
object LanPrinterDiscovery {
    private const val MAX_CONCURRENCY = 64
    // Idle Wi-Fi printers can take well over 250 ms to answer the first connection (ARP + power save).
    private const val CONNECT_TIMEOUT_MS = 1_000
    private const val RETRY_TIMEOUT_MS = 2_000

    /**
     * Returns numerically sorted IP addresses whose requested TCP [port] accepted a connection.
     * An open port does not imply any particular printer model or protocol.
     */
    suspend fun scan(port: Int = 9100): List<String> = coroutineScope {
        require(port in 1..65535) { "El puerto debe estar entre 1 y 65535" }
        val localAddress = findActivePrivateIpv4() ?: return@coroutineScope emptyList()
        val octets = localAddress.address.map { it.toInt() and 0xFF }
        val prefix = "${octets[0]}.${octets[1]}.${octets[2]}"
        val localHost = octets[3]
        val hosts = (1..254).filter { it != localHost }.map { "$prefix.$it" }

        // A second, more patient pass only when the first one found nothing.
        probe(hosts, port, CONNECT_TIMEOUT_MS)
            .ifEmpty { probe(hosts, port, RETRY_TIMEOUT_MS) }
            .sortedWith(compareBy(::ipv4NumericValue))
    }

    /** Returns the scanned subnet as "a.b.c.x", or null when there is no usable local network. */
    fun activeSubnet(): String? = runCatching {
        findActivePrivateIpv4()?.hostAddress?.substringBeforeLast('.')?.let { "$it.x" }
    }.getOrNull()

    private suspend fun probe(hosts: List<String>, port: Int, timeoutMs: Int): List<String> =
        coroutineScope {
            val semaphore = Semaphore(MAX_CONCURRENCY)
            hosts.map { ipAddress ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        coroutineContext.ensureActive()
                        if (isPortOpen(ipAddress, port, timeoutMs)) ipAddress else null
                    }
                }
            }
                .awaitAll()
                .filterNotNull()
        }

    private fun findActivePrivateIpv4(): Inet4Address? =
        NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .asSequence()
            .filter { runCatching { it.isUp && !it.isLoopback }.getOrDefault(false) }
            // Wi-Fi and Ethernet first, so a VPN or mobile-data address is not scanned instead.
            .sortedBy { if (it.name.startsWith("wlan") || it.name.startsWith("eth")) 0 else 1 }
            .flatMap { it.inetAddresses.toList().asSequence() }
            .filterIsInstance<Inet4Address>()
            .filterNot { it.isLoopbackAddress || it.isLinkLocalAddress }
            .firstOrNull(::isPrivate)


    private fun isPrivate(address: Inet4Address): Boolean {
        val bytes = address.address.map { it.toInt() and 0xFF }
        return bytes[0] == 10 ||
            (bytes[0] == 172 && bytes[1] in 16..31) ||
            (bytes[0] == 192 && bytes[1] == 168)
    }

    private fun isPortOpen(ipAddress: String, port: Int, timeoutMs: Int): Boolean =
        runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(ipAddress, port), timeoutMs)
            }
            true
        }.getOrDefault(false)

    private fun ipv4NumericValue(ipAddress: String): Long =
        ipAddress.split('.').fold(0L) { value, octet ->
            (value shl 8) or octet.toLong()
        }
}
