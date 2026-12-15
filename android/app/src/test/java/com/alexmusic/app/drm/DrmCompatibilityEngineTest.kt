package com.alexmusic.app.drm

import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for the DRM Compatibility Engine.
 */
class DrmCompatibilityEngineTest {

    private val engine = DrmCompatibilityEngine()

    // --- DRM Detection ---

    @Test
    fun `detect Widevine from DASH mpd URL`() {
        val scheme = engine.detectDrmScheme("https://example.com/stream.mpd")
        assertEquals(DrmCompatibilityEngine.DrmScheme.WIDEVINE, scheme)
    }

    @Test
    fun `detect HLS AES-128 from m3u8 URL`() {
        val scheme = engine.detectDrmScheme("https://example.com/stream.m3u8")
        assertEquals(DrmCompatibilityEngine.DrmScheme.HLS_AES128, scheme)
    }

    @Test
    fun `detect no DRM from plain mp3 URL`() {
        val scheme = engine.detectDrmScheme("https://example.com/song.mp3")
        assertEquals(DrmCompatibilityEngine.DrmScheme.NONE, scheme)
    }

    @Test
    fun `detect Widevine from URL containing widevine keyword`() {
        val scheme = engine.detectDrmScheme("https://example.com/wv/stream")
        assertEquals(DrmCompatibilityEngine.DrmScheme.WIDEVINE, scheme)
    }

    // --- Device Support ---

    @Test
    fun `Widevine is always supported on Android`() {
        assertTrue(engine.isDrmSupported(DrmCompatibilityEngine.DrmScheme.WIDEVINE))
    }

    @Test
    fun `FairPlay is not supported on Android`() {
        assertFalse(engine.isDrmSupported(DrmCompatibilityEngine.DrmScheme.FAIRPLAY))
    }

    @Test
    fun `PlayReady is not supported on Android`() {
        assertFalse(engine.isDrmSupported(DrmCompatibilityEngine.DrmScheme.PLAYREADY))
    }

    @Test
    fun `HLS AES-128 is supported`() {
        assertTrue(engine.isDrmSupported(DrmCompatibilityEngine.DrmScheme.HLS_AES128))
    }

    // --- License Diagnostics ---

    @Test
    fun `diagnose unsupported scheme returns reason`() {
        val diag = engine.diagnoseLicenseError(
            scheme = DrmCompatibilityEngine.DrmScheme.FAIRPLAY,
            errorWhat = Player.ERROR_CODE_DRM_SCHEME_UNSUPPORTED,
            errorMessage = "FairPlay not available"
        )
        assertFalse(diag.supported)
        assertNotNull(diag.errorReason)
        assertTrue(diag.errorReason!!.contains("not supported", ignoreCase = true))
    }

    @Test
    fun `diagnose license acquisition failure`() {
        val diag = engine.diagnoseLicenseError(
            scheme = DrmCompatibilityEngine.DrmScheme.WIDEVINE,
            errorWhat = Player.ERROR_CODE_DRM_LICENSE_ACQUISITION_FAILED,
            errorMessage = "403 Forbidden"
        )
        assertTrue(diag.supported)
        assertNotNull(diag.errorReason)
        assertTrue(diag.errorReason!!.contains("License server", ignoreCase = true))
    }

    @Test
    fun `diagnose device revoked`() {
        val diag = engine.diagnoseLicenseError(
            scheme = DrmCompatibilityEngine.DrmScheme.WIDEVINE,
            errorWhat = Player.ERROR_CODE_DRM_DEVICE_REVOKED,
            errorMessage = "Device revoked"
        )
        assertTrue(diag.errorReason!!.contains("revoked", ignoreCase = true))
    }

    @Test
    fun `diagnose unknown error falls back to message`() {
        val diag = engine.diagnoseLicenseError(
            scheme = DrmCompatibilityEngine.DrmScheme.WIDEVINE,
            errorWhat = 99999,
            errorMessage = "Custom error text"
        )
        assertTrue(diag.errorReason!!.contains("Custom error text"))
    }

    // --- Widevine Security Level ---

    @Test
    fun `default Widevine level is L3`() {
        assertEquals(DrmCompatibilityEngine.WidevineLevel.L3, engine.getWidevineSecurityLevel())
    }
}
