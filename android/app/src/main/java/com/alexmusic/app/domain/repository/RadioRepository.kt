package com.alexmusic.app.domain.repository

import com.alexmusic.app.domain.model.RadioStation
import kotlinx.coroutines.flow.Flow

/**
 * Repository for radio stations (Radio Browser, SomaFM, etc.).
 */
interface RadioRepository {

    /**
     * Get top-voted stations worldwide.
     */
    suspend fun getTopStations(limit: Int = 50): List<RadioStation>

    /**
     * Search stations by name, genre, or tag.
     */
    suspend fun searchStations(query: String, limit: Int = 30): List<RadioStation>

    /**
     * Get stations filtered by genre.
     */
    suspend fun getStationsByGenre(genre: String, limit: Int = 30): List<RadioStation>

    /**
     * Get stations filtered by country.
     */
    suspend fun getStationsByCountry(country: String, limit: Int = 30): List<RadioStation>

    /**
     * Get SomaFM channels.
     */
    suspend fun getSomaFMChannels(): List<RadioStation>

    /**
     * Check if a station URL is currently reachable.
     */
    suspend fun checkStationAvailability(station: RadioStation): Boolean
}
