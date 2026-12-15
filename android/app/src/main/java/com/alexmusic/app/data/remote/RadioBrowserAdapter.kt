package com.alexmusic.app.data.remote

import com.alexmusic.app.domain.model.MusicSource
import com.alexmusic.app.domain.model.RadioStation
import kotlinx.serialization.Serializable
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Query
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/**
 * Radio Browser API adapter.
 * Docs: https://www.radio-browser.info/doku.php?id=api
 *
 * Free, open-source directory of internet radio stations.
 * No auth needed. Use a public API server (de1, nl1, at1, etc.).
 */
@Singleton
class RadioBrowserAdapter @Inject constructor(
    @Named("radioBrowser") private val retrofit: Retrofit
) : RadioAdapter {

    override val source = MusicSource.RADIO_BROWSER

    private val api: RadioBrowserApi = retrofit.create(RadioBrowserApi::class.java)

    override fun isEnabled(): Boolean = true

    override suspend fun getTopStations(limit: Int): List<RadioStation> {
        return try {
            api.getTopStations(
                limit = limit,
                hideBroken = true
            ).map { it.toStation() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    override suspend fun searchStations(query: String, limit: Int): List<RadioStation> {
        return try {
            api.searchStations(
                name = query,
                limit = limit,
                hideBroken = true
            ).map { it.toStation() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    override suspend fun getStationsByGenre(genre: String, limit: Int): List<RadioStation> {
        return try {
            api.searchStations(
                genre = genre,
                limit = limit,
                hideBroken = true
            ).map { it.toStation() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    override suspend fun getStationsByCountry(country: String, limit: Int): List<RadioStation> {
        return try {
            api.searchStations(
                country = country,
                limit = limit,
                hideBroken = true
            ).map { it.toStation() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun RadioBrowserStation.toStation(): RadioStation {
        return RadioStation(
            id = stationUuid ?: name ?: "unknown",
            name = name ?: "Unknown",
            url = url ?: "",
            urlResolved = urlResolved ?: "",
            homepage = homepage ?: "",
            tags = tags?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() } ?: emptyList(),
            genre = genre ?: "",
            country = country ?: "",
            countryCode = countryCode ?: "",
            state = state ?: "",
            votes = votes ?: 0,
            votePercent = votePercent ?: 0.0,
            bitrate = bitrate ?: 0,
            favicon = favicon ?: "",
            isLive = true
        )
    }

    // --- Retrofit API ---

    interface RadioBrowserApi {
        @GET("stations/search")
        suspend fun getTopStations(
            @Query("limit") limit: Int,
            @Query("order") order: String = "vote",
            @Query("reverse") reverse: Boolean = true,
            @Query("hidebroken") hideBroken: Boolean
        ): List<RadioBrowserStation>

        @GET("stations/search")
        suspend fun searchStations(
            @Query("name") name: String? = null,
            @Query("genre") genre: String? = null,
            @Query("country") country: String? = null,
            @Query("limit") limit: Int,
            @Query("hidebroken") hideBroken: Boolean
        ): List<RadioBrowserStation>
    }

    // --- DTOs ---

    @Serializable
    data class RadioBrowserStation(
        val stationUuid: String? = null,
        val name: String? = null,
        val url: String? = null,
        val urlResolved: String? = null,
        val homepage: String? = null,
        val tags: String? = null,
        val genre: String? = null,
        val country: String? = null,
        val countryCode: String? = null,
        val state: String? = null,
        val votes: Int? = null,
        val votePercent: Double? = null,
        val bitrate: Int? = null,
        val favicon: String? = null
    )
}
