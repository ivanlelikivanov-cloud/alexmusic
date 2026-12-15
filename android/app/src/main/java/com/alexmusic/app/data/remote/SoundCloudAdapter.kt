package com.alexmusic.app.data.remote

import com.alexmusic.app.BuildConfig
import com.alexmusic.app.domain.model.AudioQuality
import com.alexmusic.app.domain.model.MusicSource
import com.alexmusic.app.domain.model.Track
import kotlinx.serialization.Serializable
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Query
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/**
 * SoundCloud API adapter.
 * Docs: https://developers.soundcloud.com/docs/api
 *
 * Requires a free client_id (register at https://developers.soundcloud.com).
 * Free tier: 100 requests/min, 1000 requests/day.
 */
@Singleton
class SoundCloudAdapter @Inject constructor(
    @Named("soundcloud") private val retrofit: Retrofit
) : PlatformAdapter {

    override val source = MusicSource.SOUNDCLOUD

    private val api: SoundCloudApi = retrofit.create(SoundCloudApi::class.java)

    override fun isEnabled(): Boolean = BuildConfig.SOUNDCLOUD_CLIENT_ID.isNotBlank()

    override suspend fun searchTracks(query: String, limit: Int): List<Track> {
        val clientId = BuildConfig.SOUNDCLOUD_CLIENT_ID
        if (clientId.isBlank()) return emptyList()
        return try {
            api.searchTracks(
                clientId = clientId,
                q = query,
                limit = limit
            ).map { it.toTrack() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    override suspend fun getTrending(limit: Int): List<Track> {
        val clientId = BuildConfig.SOUNDCLOUD_CLIENT_ID
        if (clientId.isBlank()) return emptyList()
        return try {
            // Use a broad search sorted by popularity as a trending approximation
            api.searchTracks(
                clientId = clientId,
                q = "",
                limit = limit,
                genre = "",
                ordering = "popular"
            ).map { it.toTrack() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    override suspend fun resolveStream(track: Track): String? {
        // SoundCloud stream_url requires a client_id query param for public tracks
        val clientId = BuildConfig.SOUNDCLOUD_CLIENT_ID
        if (track.streamUrl.isBlank()) return null
        return if (clientId.isNotBlank()) {
            val separator = if (track.streamUrl.contains("?")) "&" else "?"
            "${track.streamUrl}${separator}client_id=$clientId"
        } else {
            track.streamUrl
        }
    }

    private fun SoundCloudTrack.toTrack(): Track {
        return Track(
            id = "soundcloud_${id.toString()}",
            title = title ?: "Unknown",
            artist = user?.username ?: "Unknown",
            album = "",
            durationMs = duration.toLong(),
            coverUrl = artworkUrl ?: "",
            streamUrl = streamUrl ?: "",
            source = MusicSource.SOUNDCLOUD,
            quality = AudioQuality.HIGH
        )
    }

    // --- Retrofit API ---

    interface SoundCloudApi {
        @GET("search/tracks")
        suspend fun searchTracks(
            @Query("client_id") clientId: String,
            @Query("q") q: String,
            @Query("limit") limit: Int,
            @Query("genre") genre: String = "",
            @Query("ordering") ordering: String = "relevance"
        ): List<SoundCloudTrack>
    }

    // --- DTOs ---

    @Serializable
    data class SoundCloudTrack(
        val id: Long = 0,
        val title: String? = null,
        val duration: Long = 0,
        val artworkUrl: String? = null,
        val streamUrl: String? = null,
        val user: SoundCloudUser? = null,
        val genre: String? = null
    )

    @Serializable
    data class SoundCloudUser(
        val username: String? = null,
        val avatarUrl: String? = null
    )
}
