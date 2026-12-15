package com.alexmusic.app.data.remote

import com.alexmusic.app.BuildConfig
import com.alexmusic.app.domain.model.AudioQuality
import com.alexmusic.app.domain.model.MusicSource
import com.alexmusic.app.domain.model.Track
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Query
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/**
 * Jamendo Music API adapter.
 * Docs: https://developer.jamendo.com/v2/docs
 *
 * Free tier: 100 requests/min, no auth needed for public search.
 * Requires a free client_id (register at https://developer.jamendo.com).
 */
@Singleton
class JamendoAdapter @Inject constructor(
    @Named("base") private val retrofit: Retrofit,
    private val json: Json
) : PlatformAdapter {

    override val source = MusicSource.JAMENDO

    private val api: JamendoApi = retrofit.create(JamendoApi::class.java)

    // Без client_id Jamendo отвечает "Invalid Client Id" и отдаёт пусто —
    // такой источник только зря тормозит главную.
    override fun isEnabled(): Boolean = BuildConfig.JAMENDO_CLIENT_ID.isNotBlank()

    override suspend fun searchTracks(query: String, limit: Int): List<Track> {
        return try {
            val clientId = BuildConfig.JAMENDO_CLIENT_ID
            val response = api.searchTracks(
                clientId = clientId,
                search = query,
                format = "json",
                limit = limit
            )
            response.results?.map { it.toTrack() }?.filterNotNull() ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    override suspend fun getTrending(limit: Int): List<Track> {
        return try {
            val clientId = BuildConfig.JAMENDO_CLIENT_ID
            val response = api.getTrending(
                clientId = clientId,
                format = "json",
                limit = limit
            )
            response.results?.map { it.toTrack() }?.filterNotNull() ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    override suspend fun resolveStream(track: Track): String? {
        // Jamendo provides direct MP3 stream URLs in the track object.
        return if (track.streamUrl.isNotBlank()) track.streamUrl else null
    }

    private fun JamendoTrack.toTrack(): Track? {
        val id = id?.toString() ?: return null
        return Track(
            id = "jamendo_$id",
            title = name ?: "Unknown",
            artist = artist ?: "Unknown",
            album = album ?: "",
            durationMs = (duration?.toLong() ?: 0L) * 1000L,
            coverUrl = picture ?: "",
            streamUrl = audio ?: "",
            source = MusicSource.JAMENDO,
            quality = AudioQuality.MEDIUM,
            explicit = explicit == 1
        )
    }

    // --- Retrofit API ---

    interface JamendoApi {
        @GET("tracks/")
        suspend fun searchTracks(
            @Query("client_id") clientId: String,
            @Query("search") search: String,
            @Query("format") format: String,
            @Query("limit") limit: Int
        ): JamendoSearchResponse

        @GET("tracks/")
        suspend fun getTrending(
            @Query("client_id") clientId: String,
            @Query("format") format: String,
            @Query("limit") limit: Int,
            @Query("sort") sort: String = "weighting"
        ): JamendoSearchResponse
    }

    // --- DTOs ---

    @Serializable
    data class JamendoSearchResponse(
        val results: List<JamendoTrack>? = null,
        val total: Int? = null
    )

    @Serializable
    data class JamendoTrack(
        val id: Long? = null,
        val name: String? = null,
        val artist: String? = null,
        val album: String? = null,
        val duration: Int? = null,
        val picture: String? = null,
        val audio: String? = null,
        val explicit: Int? = null,
        val genre: String? = null
    )
}
