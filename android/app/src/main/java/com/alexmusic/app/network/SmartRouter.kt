package com.alexmusic.app.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

/**
 * Smart routing engine: picks the fastest available endpoint for API calls,
 * handles connection failover, and manages stream recovery.
 */
@Singleton
class SmartRouter(
    private val networkConfig: NetworkConfig
) {

    // Known mirror / fallback endpoints for each API
    private val endpointMirrors = mapOf(
        "jamendo" to listOf(
            "https://api.jamendo.com/0.2/",
            "https://www.jamendo.com/v02/"
        ),
        "soundcloud" to listOf(
            "https://api.soundcloud.com/",
            "https://m.soundcloud.com/api/"
        ),
        "audius" to listOf(
            "https://api.audius.co/",
            "https://api.audius.org/"
        ),
        "radioBrowser" to listOf(
            "https://de1.api.radio-browser.info/json/1.0/",
            "https://nl1.api.radio-browser.info/json/1.0/",
            "https://at1.api.radio-browser.info/json/1.0/"
        ),
        "somaFM" to listOf(
            "https://api.somafm.com/"
        ),
        "archive" to listOf(
            "https://archive.org/",
            "https://ia800300.us.archive.org/"
        ),
        "deezer" to listOf(
            "https://api.deezer.com/"
        )
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    /**
     * Get the best available base URL for a given source.
     * Tries mirrors in order of recorded latency.
     */
    suspend fun getBestBaseUrl(source: String): String {
        val mirrors = endpointMirrors[source] ?: return ""
        if (mirrors.size == 1) return mirrors.first()

        return mirrors.minByOrNull { mirror ->
            val host = extractHost(mirror)
            networkConfig.getBestEndpoint(host)?.latencyMs ?: Long.MAX_VALUE
        } ?: mirrors.first()
    }

    /**
     * Check if a stream URL is reachable (HEAD request).
     */
    suspend fun checkStream(url: String, timeoutMs: Long = 8000): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .head()
                    .build()
                val call = client.newCall(request)
                call.timeout().timeout(timeoutMs, TimeUnit.MILLISECONDS)
                val response = call.execute()
                val ok = response.isSuccessful || response.code in 200..299
                response.close()
                ok
            } catch (_: Exception) {
                false
            }
        }
    }

    /**
     * Range GET probe: googlevideo rejects mismatched / restricted URLs with 403
     * while still answering a 1-byte range request for playable ones.
     */
    suspend fun checkStreamRange(url: String, timeoutMs: Long = 8000): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("Range", "bytes=0-1")
                    .get()
                    .build()
                val call = client.newCall(request)
                call.timeout().timeout(timeoutMs, TimeUnit.MILLISECONDS)
                call.execute().use { it.isSuccessful || it.code in 200..299 }
            } catch (_: Exception) {
                false
            }
        }
    }

    /**
     * Attempt to recover a broken stream by re-resolving the URL.
     */
    suspend fun recoverStream(source: String, originalUrl: String): String? {
        // For radio: re-resolve via Radio Browser
        if (source == "radioBrowser" || source == "somaFM") {
            return try {
                val baseUrl = getBestBaseUrl(source)
                baseUrl + originalUrl
            } catch (_: Exception) {
                null
            }
        }
        return null
    }

    /**
     * Run a full network diagnostic and return a report.
     */
    suspend fun runDiagnostics(): NetworkDiagnosticsReport {
        val dnsResults = networkConfig.runConnectivityCheck(
            listOf("api.jamendo.com", "api.soundcloud.com", "api.audius.co",
                   "de1.api.radio-browser.info", "api.somafm.com", "archive.org", "api.deezer.com")
        )

        val reachable = dnsResults.filterValues { it >= 0 }
        val unreachable = dnsResults.filterValues { it < 0 }

        return NetworkDiagnosticsReport(
            timestamp = System.currentTimeMillis(),
            dnsResults = dnsResults,
            reachableHosts = reachable.keys.toList(),
            unreachableHosts = unreachable.keys.toList(),
            dpiDetected = networkConfig.dpiDiagnostics.isDpiDetected,
            dpiEvidence = networkConfig.dpiDiagnostics.evidence,
            allReachable = unreachable.isEmpty()
        )
    }

    private fun extractHost(url: String): String {
        return try {
            java.net.URI(url).host ?: url
        } catch (_: Exception) {
            url
        }
    }
}

data class NetworkDiagnosticsReport(
    val timestamp: Long,
    val dnsResults: Map<String, Long>,
    val reachableHosts: List<String>,
    val unreachableHosts: List<String>,
    val dpiDetected: Boolean,
    val dpiEvidence: String,
    val allReachable: Boolean
)
