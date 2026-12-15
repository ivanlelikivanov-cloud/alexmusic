package com.alexmusic.app.data.remote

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
 * Audius API adapter.
 * Docs: https://docs.audius.co/
 *
 * Free tier: 300 requests/min, no auth needed for public search.
 * Audius is a decentralized music platform — all tracks are free.
 */
@Singleton
class AudiusAdapter @Inject constructor(
    @Named("audius") private val retrofit: Retrofit
) : PlatformAdapter {

    override val source = MusicSource.AUDIUS

    private companion object {
        const val APP_NAME = "AlexMusic"
    }

    private val api: AudiusApi = retrofit.create(AudiusApi::class.java)

    override fun isEnabled(): Boolean = true

    override suspend fun searchTracks(query: String, limit: Int): List<Track> {
        return try {
            val response = api.searchTracks(
                q = query,
                limit = limit,
                appName = APP_NAME
            )
            response.data?.map { it.toTrack() } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    override suspend fun getTrending(limit: Int): List<Track> {
        return try {
            val response = api.getTrending(limit = limit, appName = APP_NAME)
            response.data?.map { it.toTrack() } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    override suspend fun resolveStream(track: Track): String? {
        // Audius stream: direct CDN url from the track object, else the
        // /stream endpoint which 302-redirects to the CDN (ExoPlayer follows it).
        if (track.streamUrl.isNotBlank()) return track.streamUrl
        val numericId = track.id.removePrefix("audius_").substringBefore("_")
        if (numericId.isBlank()) return null
        return "https://api.audius.co/v1/tracks/$numericId/stream?app_name=$APP_NAME"
    }

    private fun AudiusTrack.toTrack(): Track {
        return Track(
            id = "audius_${trackId ?: id ?: uuid ?: title}",
            title = title ?: "Unknown",
            artist = user?.name ?: user?.handle ?: "Unknown",
            album = "",
            durationMs = (duration ?: 0).toLong() * 1000L,
            coverUrl = coverArtUrl ?: "",
            // Прямой CDN-URL из поиска часто отвечает 503 (мёртвый узел).
            // Всегда резолвим через /v1/tracks/{id}/stream — он 302-редиректит
            // на рабочий CDN. ExoPlayer редиректы проходит.
            streamUrl = "",
            source = MusicSource.AUDIUS,
            quality = AudioQuality.HIGH
        )
    }

    // --- Retrofit API ---

    interface AudiusApi {
        @GET("v1/tracks/search")
        suspend fun searchTracks(
            @Query("query") q: String,
            @Query("limit") limit: Int,
            @Query("app_name") appName: String
        ): AudiusSearchResponse

        @GET("v1/tracks/trending")
        suspend fun getTrending(
            @Query("limit") limit: Int,
            @Query("app_name") appName: String
        ): AudiusSearchResponse
    }

    // --- DTOs ---

    @Serializable
    data class AudiusSearchResponse(
        val data: List<AudiusTrack>? = null
    )

    @Serializable
    data class AudiusTrack(
        val id: String? = null,
        @kotlinx.serialization.SerialName("track_id")
        val trackId: Long? = null,
        val uuid: String? = null,
        val title: String? = null,
        val duration: Int? = null,
        val coverArtUrl: String? = null,
        val streamUrl: String? = null,
        val user: AudiusUser? = null,
        val stream: AudiusStream? = null
    )

    @Serializable
    data class AudiusStream(
        val url: String? = null
    )

    @Serializable
    data class AudiusUser(
        val name: String? = null,
        val handle: String? = null
    )
}
