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

/** Discovers hosts exposing a TCP printer port on the local subnet and on the usual router ranges. */
object LanPrinterDiscovery {
    private const val MAX_CONCURRENCY = 128

    /** Ranges that home and shop routers ship with, most frequent first. */
    private val COMMON_PREFIXES = listOf(
        "192.168.1", "192.168.0", "192.168.100", "192.168.123", "192.168.2",
        "192.168.10", "192.168.8", "192.168.68", "10.0.0", "10.0.1"
    )
    // Idle Wi-Fi printers can take well over 250 ms to answer the first connection (ARP + power save).
    private const val CONNECT_TIMEOUT_MS = 1_000
    private const val RETRY_TIMEOUT_MS = 2_000

    /**
     * Returns the IP addresses whose TCP [port] accepted a connection, scanning the tablet subnet,
     * the subnets of [hints] (addresses or "a.b.c" ranges) and then the common router ranges.
     * A range on another network only answers when the router lets the tablet reach it.
     * An open port does not imply any particular printer model or protocol.
     */
    suspend fun scan(port: Int = 9100, hints: List<String> = emptyList()): List<String> = coroutineScope {
        require(port in 1..65535) { "El puerto debe estar entre 1 y 65535" }
        val localAddress = findActivePrivateIpv4() ?: return@coroutineScope emptyList()
        val local = localAddress.hostAddress.orEmpty()
        val prefixes = prefixesToScan(local, hints)
        val found = mutableListOf<String>()
        for (prefix in prefixes) {
            val hosts = (1..254).map { "$prefix.$it" }.filter { it != local }
            found += probe(hosts, port, CONNECT_TIMEOUT_MS).sortedWith(compareBy(::ipv4NumericValue))
        }
        // Idle printers may miss the first pass: retry the nearest ranges with more patience.
        if (found.isEmpty()) {
            for (prefix in prefixes.take(2)) {
                val hosts = (1..254).map { "$prefix.$it" }.filter { it != local }
                found += probe(hosts, port, RETRY_TIMEOUT_MS)
            }
        }
        found
    }

    internal fun prefixesToScan(localAddress: String?, hints: List<String>): List<String> {
        val hinted = (listOfNotNull(localAddress) + hints).mapNotNull(::prefixOf)
        return (hinted + COMMON_PREFIXES).distinct()
    }

    private fun prefixOf(value: String): String? {
        val parts = value.trim().split('.').filter { it.isNotEmpty() }
        if (parts.size !in 3..4 || parts.any { it.toIntOrNull() !in 0..255 }) return null
        return parts.take(3).joinToString(".")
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
