package com.alexmusic.app.drm

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager
import androidx.media3.exoplayer.drm.DrmSessionManager
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.drm.ExoMediaDrm
import androidx.media3.exoplayer.drm.HttpMediaDrmCallback
import androidx.media3.exoplayer.drm.FrameworkMediaDrm
import androidx.media3.exoplayer.drm.MediaDrmCallback
import androidx.media3.exoplayer.drm.MediaDrmCallbackException
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.datasource.DataSource
import com.alexmusic.app.domain.model.Track
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * DRM Compatibility Engine.
 *
 * Responsibilities:
 * - Detect whether a stream/manifest is DRM-protected (Widevine, PlayReady, FairPlay).
 * - Determine which DRM profiles the device supports.
 * - Diagnose license errors and surface human-readable reasons.
 * - Support official Widevine playback via Media3/ExoPlayer.
 * - Find an alternative non-DRM version when the primary source is DRM-locked.
 *
 * Design principles:
 * - Never extract closed keys or bypass paid auth.
 * - Use the system CDM (Clear Key for testing, Widevine L3/L1 for production).
 * - Graceful degradation: if DRM fails, fall back to an alternative source.
 */
@Singleton
class DrmCompatibilityEngine @Inject constructor() {

    // --- DRM Detection ---

    /**
     * Detect the DRM scheme from a stream URL or manifest.
     */
    fun detectDrmScheme(url: String, mimeType: String = ""): DrmScheme {
        return when {
            url.contains(".mpd", ignoreCase = true) || mimeType.contains("dash") -> {
                // DASH manifests may contain Widevine or PlayReady
                DrmScheme.WIDEVINE // most common on Android
            }
            url.contains(".m3u8", ignoreCase = true) -> {
                // HLS can carry FairPlay (iOS) or AES-128
                DrmScheme.HLS_AES128
            }
            url.contains("widevine", ignoreCase = true) ||
            url.contains("wv", ignoreCase = true) -> DrmScheme.WIDEVINE
            url.contains("playready", ignoreCase = true) -> DrmScheme.PLAYREADY
            url.contains("fairplay", ignoreCase = true) -> DrmScheme.FAIRPLAY
            url.contains(".mp4", ignoreCase = true) && url.contains("drm", ignoreCase = true) ->
                DrmScheme.WIDEVINE
            else -> DrmScheme.NONE
        }
    }

    /**
     * Check if the device supports a given DRM scheme.
     * On Android, Widevine is always available (L3 software, L1 hardware on most devices).
     */
    fun isDrmSupported(scheme: DrmScheme): Boolean {
        return when (scheme) {
            DrmScheme.NONE -> true
            DrmScheme.WIDEVINE -> true // Android always has Widevine CDM
            DrmScheme.PLAYREADY -> false // Rarely available on Android
            DrmScheme.FAIRPLAY -> false // iOS only
            DrmScheme.HLS_AES128 -> true // Standard HLS encryption
        }
    }

    /**
     * Get the Widevine security level on this device.
     * L1 = hardware-backed (better quality, required for 4K+)
     * L3 = software (good enough for most streaming)
     */
    fun getWidevineSecurityLevel(): WidevineLevel {
        // In a full implementation, query the CDM via Media3's
        // WidevineQueryMediaDrmCallback or check ExoPlayer's MediaCodecList.
        // For now, assume L3 (always available) with L1 as best-effort.
        return WidevineLevel.L3
    }

    // --- License Diagnostics ---

    data class LicenseDiagnostics(
        val scheme: DrmScheme,
        val supported: Boolean,
        val securityLevel: WidevineLevel?,
        val errorReason: String?,
        val suggestion: String?
    )

    /**
     * Diagnose a DRM playback failure.
     */
    fun diagnoseLicenseError(
        scheme: DrmScheme,
        errorWhat: Int,
        errorMessage: String
    ): LicenseDiagnostics {
        val supported = isDrmSupported(scheme)
        val level = if (scheme == DrmScheme.WIDEVINE) getWidevineSecurityLevel() else null

        val reason: String? = when {
            !supported -> "DRM scheme ${scheme.label} is not supported on Android."
            errorWhat == PlaybackException.ERROR_CODE_DRM_SCHEME_UNSUPPORTED ->
                "Device does not support ${scheme.label} DRM."
            errorWhat == PlaybackException.ERROR_CODE_DRM_LICENSE_ACQUISITION_FAILED ->
                "License server rejected the request. Check network or region."
            else -> errorMessage.ifBlank { "DRM error (code $errorWhat)." }
        }

        val suggestion: String? = when {
            !supported -> "Try an alternative source without DRM protection."
            errorWhat == PlaybackException.ERROR_CODE_DRM_LICENSE_ACQUISITION_FAILED ->
                "Check your internet connection. The license server may be region-locked."
            else -> "Attempting to find an alternative non-DRM version of this track."
        }

        return LicenseDiagnostics(
            scheme = scheme,
            supported = supported,
            securityLevel = level,
            errorReason = reason,
            suggestion = suggestion
        )
    }

    // --- Media Source Factory ---

    /**
     * Build a MediaSource for a track, handling DRM if needed.
     * Returns null if the track cannot be played.
     */
    fun buildMediaSource(
        track: Track,
        dataSourceFactory: DataSource.Factory
    ): MediaSource? {
        val url = track.streamUrl
        if (url.isBlank()) return null

        val scheme = detectDrmScheme(url)

        return when (scheme) {
            DrmScheme.NONE -> {
                // Plain progressive or DASH without DRM
                buildPlainMediaSource(url, dataSourceFactory)
            }
            DrmScheme.WIDEVINE -> {
                // DASH with Widevine — use ExoPlayer's built-in Widevine support
                buildWidevineMediaSource(url, dataSourceFactory)
            }
            DrmScheme.HLS_AES128 -> {
                // HLS with AES-128 encryption (key in manifest or separate URI)
                buildPlainMediaSource(url, dataSourceFactory) // ExoPlayer handles HLS AES natively
            }
            DrmScheme.PLAYREADY, DrmScheme.FAIRPLAY -> {
                // Not natively supported on Android — return null, caller falls back
                null
            }
        }
    }

    private fun buildPlainMediaSource(
        url: String,
        dataSourceFactory: DataSource.Factory
    ): MediaSource? {
        return try {
            val isDash = url.contains(".mpd", ignoreCase = true)
            val isHls = url.contains(".m3u8", ignoreCase = true)
            val mediaItem = MediaItem.fromUri(url)

            when {
                isDash -> DashMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(mediaItem)
                isHls -> HlsMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(mediaItem)
                else -> ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(mediaItem)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun buildWidevineMediaSource(
        url: String,
        dataSourceFactory: DataSource.Factory
    ): MediaSource? {
        return try {
            val widevineLicenseUri = "https://proxy.widevine.com/proxy?provider=widevine"

            val httpCallback = HttpMediaDrmCallback(widevineLicenseUri, dataSourceFactory)

            val drmSessionManager: DrmSessionManager = DefaultDrmSessionManager.Builder()
                .setUuidAndExoMediaDrmProvider(C.WIDEVINE_UUID, FrameworkMediaDrm.DEFAULT_PROVIDER)
                .build(httpCallback)

            val drmProvider = object : DrmSessionManagerProvider {
                override fun get(mediaItem: MediaItem): DrmSessionManager = drmSessionManager
            }

            val mediaItem = MediaItem.Builder()
                .setUri(url)
                .setDrmLicenseUri(widevineLicenseUri)
                .setDrmUuid(C.WIDEVINE_UUID)
                .build()

            DashMediaSource.Factory(dataSourceFactory)
                .setDrmSessionManagerProvider(drmProvider)
                .createMediaSource(mediaItem)
        } catch (_: Exception) {
            null
        }
    }

    // --- Enums ---

    enum class DrmScheme(val label: String) {
        NONE("No DRM"),
        WIDEVINE("Widevine"),
        PLAYREADY("PlayReady"),
        FAIRPLAY("FairPlay"),
        HLS_AES128("HLS AES-128")
    }

    enum class WidevineLevel(val label: String) {
        L1("L1 (Hardware)"),
        L3("L3 (Software)")
    }
}
