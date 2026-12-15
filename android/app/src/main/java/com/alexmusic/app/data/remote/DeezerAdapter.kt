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
 * Deezer API adapter.
 * Docs: https://developers.deezer.com/api
 *
 * Free tier: 1200 requests/hour, no auth needed for public search.
 * Trending uses the global chart endpoint (chart/0/tracks) which is
 * more reliable than track/top (which requires a country param).
 */
@Singleton
class DeezerAdapter @Inject constructor(
    @Named("deezer") private val retrofit: Retrofit
) : PlatformAdapter {

    override val source = MusicSource.DEEZER

    private val api: DeezerApi = retrofit.create(DeezerApi::class.java)

    override fun isEnabled(): Boolean = true

    override suspend fun searchTracks(query: String, limit: Int): List<Track> {
        return try {
            val response = api.searchTracks(
                q = query,
                limit = limit
            )
            response.data?.map { it.toTrack() } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    override suspend fun getTrending(limit: Int): List<Track> {
        return try {
            // Use global chart (chart_id=0) — more reliable than track/top
            val response = api.getChartTracks(
                chartId = 0,
                limit = limit
            )
            val tracks = response.data?.map { it.toTrack() } ?: emptyList()
            if (tracks.isNotEmpty()) tracks
            else {
                // Fallback: search for popular tracks
                val fallback = api.searchTracks(q = "top hits", limit = limit)
                fallback.data?.map { it.toTrack() } ?: emptyList()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    override suspend fun resolveStream(track: Track): String? {
        // Deezer: preview (30s) is free, full stream needs a token.
        return if (track.streamUrl.isNotBlank()) track.streamUrl else null
    }

    private fun DeezerTrack.toTrack(): Track {
        return Track(
            id = "deezer_${id}",
            title = title ?: "Unknown",
            artist = artist?.name ?: "Unknown",
            album = album?.title ?: "",
            durationMs = duration.toLong() * 1000L,
            coverUrl = album?.coverBig ?: album?.cover ?: "",
            streamUrl = preview ?: "",
            source = MusicSource.DEEZER,
            quality = AudioQuality.MEDIUM,
            explicit = explicit == 1
        )
    }

    // --- Retrofit API ---

    interface DeezerApi {
        @GET("search/tracks")
        suspend fun searchTracks(
            @Query("q") q: String,
            @Query("limit") limit: Int
        ): DeezerTrackResponse

        @GET("chart/{chartId}/tracks")
        suspend fun getChartTracks(
            @retrofit2.http.Path("chartId") chartId: Int,
            @Query("limit") limit: Int
        ): DeezerTrackResponse
    }

    // --- DTOs ---

    @Serializable
    data class DeezerTrackResponse(
        val data: List<DeezerTrack>? = null,
        val total: Int? = null
    )

    @Serializable
    data class DeezerTrack(
        val id: Long = 0,
        val title: String? = null,
        val duration: Int = 0,
        val preview: String? = null,
        val explicit: Int = 0,
        val artist: DeezerArtist? = null,
        val album: DeezerAlbum? = null
    )

    @Serializable
    data class DeezerArtist(
        val id: Long = 0,
        val name: String? = null
    )

    @Serializable
    data class DeezerAlbum(
        val id: Long = 0,
        val title: String? = null,
        val cover: String? = null,
        val coverBig: String? = null
    )
}
