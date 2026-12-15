package com.alexmusic.app.domain.repository

import com.alexmusic.app.domain.model.Track
import kotlinx.coroutines.flow.Flow

/**
 * Unified repository for searching and fetching tracks across all platforms.
 */
interface TrackRepository {

    /**
     * Search across all connected sources concurrently.
     * Results are deduplicated and sorted by relevance.
     */
    suspend fun multiSearch(query: String, limit: Int = 50): List<Track>

    /**
     * Search a specific source.
     */
    suspend fun search(source: String, query: String, limit: Int = 20): List<Track>

    /**
     * Get trending / popular tracks (home feed).
     */
    suspend fun getTrending(limit: Int = 30): List<Track>

    /**
     * Get trending tracks from a specific source (for per-platform home sections).
     */
    suspend fun getTrendingBySource(source: String, limit: Int = 6): List<Track>

    /**
     * Resolve a playable stream URL for a track (Yandex/VK/YouTube return empty streamUrl
     * until this is called). Returns null when no stream could be resolved.
     */
    suspend fun resolveStream(track: Track): String?

    /**
     * True when the track's stream URL is a ~30 s preview clip
     * (Deezer / Spotify / iTunes) and playback needs a full-length source.
     */
    fun isPreviewStream(track: Track): Boolean

    /**
     * True when the track's stream URL is an actual audio stream:
     * not blank, not a 30 s preview and not a search / watch page.
     */
    fun isPlayableStream(track: Track): Boolean

    /**
     * Verify that a track's stream URL is reachable.
     */
    suspend fun verifyStream(track: Track): StreamStatus

    /**
     * Find an alternative source for the same track.
     */
    suspend fun findAlternative(track: Track): Track?
}

enum class StreamStatus {
    AVAILABLE,
    UNAVAILABLE,
    DRM_PROTECTED,
    RATE_LIMITED,
    UNKNOWN
}
