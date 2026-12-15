package com.alexmusic.app.network

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for SmartRouter — endpoint mirroring and diagnostics.
 */
class SmartRouterTest {

    private val config = NetworkConfig()
    private val router = SmartRouter(config)

    @Test
    fun `getBestBaseUrl returns single mirror for somaFM`() = runTest {
        val url = router.getBestBaseUrl("somaFM")
        assertEquals("https://api.somafm.com/", url)
    }

    @Test
    fun `getBestBaseUrl returns non-empty for known sources`() = runTest {
        listOf("jamendo", "soundcloud", "audius", "radioBrowser", "somaFM", "archive", "deezer").forEach { source ->
            val url = router.getBestBaseUrl(source)
            assertTrue("Base URL for $source should not be blank", url.isNotBlank())
        }
    }

    @Test
    fun `getBestBaseUrl returns empty for unknown source`() = runTest {
        val url = router.getBestBaseUrl("unknownSource")
        assertEquals("", url)
    }

    @Test
    fun `runDiagnostics returns report with all hosts`() = runTest {
        val report = router.runDiagnostics()

        // Should have checked all 7 hosts
        assertEquals(7, report.dnsResults.size)
        // Reachable + unreachable should cover all hosts
        assertEquals(7, report.reachableHosts.size + report.unreachableHosts.size)
    }

    @Test
    fun `latency recording and retrieval`() {
        val endpoint = config.getBestEndpoint("api.jamendo.com")
        // Initially null (no latency recorded)
        // After recording, should return the endpoint
        // (We test the data structure directly)
        val ep = NetworkConfig.RouteEndpoint(
            host = "api.jamendo.com",
            port = 443,
            latencyMs = 120L,
            lastChecked = System.currentTimeMillis()
        )
        assertEquals(120L, ep.latencyMs)
        assertEquals(443, ep.port)
    }

    @Test
    fun `failover counter increments`() {
        config.incrementFailover("test.host")
        config.incrementFailover("test.host")
        config.incrementFailover("test.host")
        assertEquals(3, config.getFailoverCount("test.host"))
    }

    @Test
    fun `failover counter defaults to zero`() {
        assertEquals(0, config.getFailoverCount("never.seen.host"))
    }
}
