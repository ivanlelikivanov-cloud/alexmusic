package com.alexmusic.app.network

import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Singleton

/**
 * Central network configuration and diagnostics.
 *
 * Handles:
 * - DNS resolution with fallback resolvers
 * - TLS diagnostics
 * - Connection failover
 * - Smart routing (pick fastest endpoint)
 * - DPI detection heuristics
 */
@Singleton
class NetworkConfig() {

    // --- DNS ---
    data class DnsConfig(
        val primaryResolver: String = "system",
        val fallbackResolvers: List<String> = listOf("1.1.1.1", "8.8.8.8"),
        val timeoutMs: Long = 5000
    )

    var dnsConfig = DnsConfig()

    // --- TLS ---
    data class TlsConfig(
        val minProtocol: String = "TLSv1.2",
        val enabledCiphers: List<String> = emptyList(), // empty = system defaults
        val verifyCertificates: Boolean = true
    )

    var tlsConfig = TlsConfig()

    // --- Routing ---
    data class RouteEndpoint(
        val host: String,
        val port: Int = 443,
        val latencyMs: Long = Long.MAX_VALUE,
        val lastChecked: Long = 0L
    )

    private val endpointLatencies = ConcurrentHashMap<String, RouteEndpoint>()
    private val failoverCounters = ConcurrentHashMap<String, AtomicInteger>()

    // --- DPI detection ---
    data class DpiDiagnostics(
        val isDpiDetected: Boolean = false,
        val detectedAt: Long = 0L,
        val evidence: String = "",
        val suggestedMitigation: String = ""
    )

    var dpiDiagnostics = DpiDiagnostics()

    /**
     * Build an OkHttp interceptor that implements smart routing and failover.
     */
    fun buildRoutingInterceptor(): Interceptor = Interceptor { chain ->
        val request = chain.request()
        var lastException: IOException? = null

        // Try primary host first (2 attempts max — a 3rd retry only adds latency)
        for (attempt in 0..1) {
            try {
                val response = chain.proceed(request)
                if (response.isSuccessful) {
                    recordLatency(request.url.host, response)
                    return@Interceptor response
                }
                // 429 = rate limited, 503 = unavailable — try failover
                if (response.code in listOf(429, 503, 502)) {
                    response.close()
                    lastException = IOException("HTTP ${response.code} from ${request.url.host}")
                    incrementFailover(request.url.host)
                    continue
                }
                return@Interceptor response
            } catch (e: IOException) {
                lastException = e
                incrementFailover(request.url.host)
            }
        }

        // All attempts failed — check DPI heuristics
        checkDpiHeuristics(lastException)
        throw lastException ?: IOException("Network failure after 3 attempts")
    }

    /**
     * Record response latency for an endpoint.
     */
    fun recordLatency(host: String, response: Response) {
        val latency = response.headers["X-Response-Time"]?.toLongOrNull() ?: 0L
        endpointLatencies[host] = RouteEndpoint(
            host = host,
            port = response.request.url.port,
            latencyMs = latency,
            lastChecked = System.currentTimeMillis()
        )
    }

    /**
     * Get the best (lowest latency) endpoint for a given host pattern.
     */
    fun getBestEndpoint(hostPattern: String): RouteEndpoint? {
        return endpointLatencies.entries
            .filter { it.key.contains(hostPattern, ignoreCase = true) }
            .minByOrNull { it.value.latencyMs }
            ?.value
    }

    /**
     * Increment failover counter for a host.
     */
    fun incrementFailover(host: String) {
        failoverCounters.getOrPut(host) { AtomicInteger(0) }.incrementAndGet()
    }

    /**
     * Get failover count for a host.
     */
    fun getFailoverCount(host: String): Int =
        failoverCounters[host]?.get() ?: 0

    /**
     * Simple DPI heuristic: detect if failures look like deep packet inspection.
     */
    private fun checkDpiHeuristics(exception: IOException?) {
        if (exception == null) return
        val msg = exception.message?.lowercase() ?: ""

        val dpiIndicators = listOf(
            "ssl handshake", "certificate", "tls", "protocol_version",
            "reset by peer", "connection reset", "unexpected eof"
        )

        val isLikelyDpi = dpiIndicators.any { msg.contains(it) }
        if (isLikelyDpi) {
            dpiDiagnostics = DpiDiagnostics(
                isDpiDetected = true,
                detectedAt = System.currentTimeMillis(),
                evidence = exception.message ?: "",
                suggestedMitigation = "Consider using a different network, enabling HTTP/3, or using a SOCKS5 proxy in Settings."
            )
        }
    }

    /**
     * Run a lightweight connectivity check against a list of hosts.
     */
    suspend fun runConnectivityCheck(hosts: List<String>): Map<String, Long> {
        val results = mutableMapOf<String, Long>()
        for (host in hosts) {
            val start = System.currentTimeMillis()
            try {
                java.net.InetAddress.getByName(host)
                results[host] = System.currentTimeMillis() - start
            } catch (_: Exception) {
                results[host] = -1L
            }
        }
        return results
    }
}
