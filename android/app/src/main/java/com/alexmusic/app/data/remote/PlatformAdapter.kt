package com.alexmusic.app.data.remote

import com.alexmusic.app.domain.model.MusicSource
import com.alexmusic.app.domain.model.RadioStation
import com.alexmusic.app.domain.model.Track

/**
 * Common interface for all music platform adapters.
 * Each adapter encapsulates the API-specific logic for one source.
 */
interface PlatformAdapter {

    /** Unique source identifier. */
    val source: MusicSource

    /** Human-readable label for UI. */
    val displayName: String get() = source.label

    /** Whether this source is currently enabled (user toggle / API key present). */
    fun isEnabled(): Boolean

    /**
     * Search for tracks matching [query].
     * Returns an empty list on failure — never throws.
     */
    suspend fun searchTracks(query: String, limit: Int = 20): List<Track>

    /**
     * Fetch trending / popular tracks (home feed).
     */
    suspend fun getTrending(limit: Int = 20): List<Track>

    /**
     * Resolve a playable stream URL for the given track.
     * Returns null if the track is not playable (DRM, geo-block, etc.).
     */
    suspend fun resolveStream(track: Track): String?

    companion object {
        const val DEFAULT_SEARCH_LIMIT = 20
    }
}

/**
 * Adapter for radio-station sources (Radio Browser, SomaFM).
 */
interface RadioAdapter {

    val source: MusicSource
    val displayName: String get() = source.label

    fun isEnabled(): Boolean

    suspend fun getTopStations(limit: Int = 50): List<RadioStation>
    suspend fun searchStations(query: String, limit: Int = 30): List<RadioStation>
    suspend fun getStationsByGenre(genre: String, limit: Int = 30): List<RadioStation>
    suspend fun getStationsByCountry(country: String, limit: Int = 30): List<RadioStation>
}
