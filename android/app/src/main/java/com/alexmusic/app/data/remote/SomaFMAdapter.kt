package com.alexmusic.app.data.remote

import com.alexmusic.app.domain.model.MusicSource
import com.alexmusic.app.domain.model.RadioStation
import kotlinx.serialization.Serializable
import retrofit2.Retrofit
import retrofit2.http.GET
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/**
 * SomaFM API adapter.
 * Docs: https://somafm.com/somafm-api
 *
 * Free internet radio with 30+ channels. No auth needed.
 * Stream URLs are direct MP3/AAC streams.
 */
@Singleton
class SomaFMAdapter @Inject constructor(
    @Named("somaFM") private val retrofit: Retrofit
) : RadioAdapter {

    override val source = MusicSource.SOMAFM

    private val api: SomaFMApi = retrofit.create(SomaFMApi::class.java)

    override fun isEnabled(): Boolean = true

    override suspend fun getTopStations(limit: Int): List<RadioStation> {
        return try {
            val response = api.getChannels()
            response.channels?.take(limit)?.map { it.toStation() } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    override suspend fun searchStations(query: String, limit: Int): List<RadioStation> {
        return try {
            val all = api.getChannels().channels ?: emptyList()
            all.filter {
                it.name?.contains(query, ignoreCase = true) == true ||
                it.description?.contains(query, ignoreCase = true) == true ||
                it.tags?.contains(query, ignoreCase = true) == true
            }.take(limit).map { it.toStation() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    override suspend fun getStationsByGenre(genre: String, limit: Int): List<RadioStation> {
        return try {
            val all = api.getChannels().channels ?: emptyList()
            all.filter {
                it.tags?.contains(genre, ignoreCase = true) == true ||
                it.name?.contains(genre, ignoreCase = true) == true
            }.take(limit).map { it.toStation() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    override suspend fun getStationsByCountry(country: String, limit: Int): List<RadioStation> {
        // SomaFM is US-based; return all if country matches
        return try {
            val all = api.getChannels().channels ?: emptyList()
            if (country.equals("United States", ignoreCase = true) ||
                country.equals("US", ignoreCase = true)
            ) all.take(limit).map { it.toStation() } else emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun SomaFMChannel.toStation(): RadioStation {
        return RadioStation(
            id = "somafm_${id ?: name}",
            name = name ?: "Unknown",
            url = url ?: "",
            urlResolved = url ?: "",
            homepage = "https://somafm.com/",
            tags = tags?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() } ?: emptyList(),
            genre = tags ?: "",
            country = "United States",
            countryCode = "US",
            state = "",
            votes = 0,
            votePercent = 0.0,
            bitrate = bitrate ?: 0,
            favicon = "",
            isLive = true
        )
    }

    // --- Retrofit API ---

    interface SomaFMApi {
        @GET("channels.json")
        suspend fun getChannels(): SomaFMChannelsResponse
    }

    // --- DTOs ---

    @Serializable
    data class SomaFMChannelsResponse(
        val channels: List<SomaFMChannel>? = null
    )

    @Serializable
    data class SomaFMChannel(
        val id: String? = null,
        val name: String? = null,
        val description: String? = null,
        val bitrate: Int? = null,
        val url: String? = null,
        val tags: String? = null
    )
}
