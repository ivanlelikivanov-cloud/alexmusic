package com.alexmusic.app.data.repository

import com.alexmusic.app.data.remote.RadioAdapter
import com.alexmusic.app.domain.model.RadioStation
import com.alexmusic.app.domain.repository.RadioRepository
import com.alexmusic.app.network.SmartRouter
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Multi-source radio station repository.
 * Aggregates stations from Radio Browser and SomaFM.
 */
@Singleton
class RadioRepositoryImpl @Inject constructor(
    private val adapters: List<RadioAdapter>,
    private val smartRouter: SmartRouter
) : RadioRepository {

    private val enabledAdapters: List<RadioAdapter>
        get() = adapters.filter { it.isEnabled() }

    override suspend fun getTopStations(limit: Int): List<RadioStation> {
        val results = coroutineScope {
            enabledAdapters.map { adapter ->
                async {
                    try {
                        adapter.getTopStations(limit / maxOf(enabledAdapters.size, 1) + 5)
                    } catch (_: Exception) {
                        emptyList()
                    }
                }
            }.map { it.await() }
        }
        return results.flatten().distinctBy { it.id }.take(limit)
    }

    override suspend fun searchStations(query: String, limit: Int): List<RadioStation> {
        if (query.isBlank()) return getTopStations(limit)
        val results = coroutineScope {
            enabledAdapters.map { adapter ->
                async {
                    try {
                        adapter.searchStations(query, limit / maxOf(enabledAdapters.size, 1) + 5)
                    } catch (_: Exception) {
                        emptyList()
                    }
                }
            }.map { it.await() }
        }
        return results.flatten().distinctBy { it.id }.take(limit)
    }

    override suspend fun getStationsByGenre(genre: String, limit: Int): List<RadioStation> {
        val results = coroutineScope {
            enabledAdapters.map { adapter ->
                async {
                    try {
                        adapter.getStationsByGenre(genre, limit / maxOf(enabledAdapters.size, 1) + 5)
                    } catch (_: Exception) {
                        emptyList()
                    }
                }
            }.map { it.await() }
        }
        return results.flatten().distinctBy { it.id }.take(limit)
    }

    override suspend fun getStationsByCountry(country: String, limit: Int): List<RadioStation> {
        val results = coroutineScope {
            enabledAdapters.map { adapter ->
                async {
                    try {
                        adapter.getStationsByCountry(country, limit / maxOf(enabledAdapters.size, 1) + 5)
                    } catch (_: Exception) {
                        emptyList()
                    }
                }
            }.map { it.await() }
        }
        return results.flatten().distinctBy { it.id }.take(limit)
    }

    override suspend fun getSomaFMChannels(): List<RadioStation> {
        val soma = enabledAdapters.firstOrNull { it.source.name == "SOMAFM" }
            ?: return emptyList()
        return try {
            soma.getTopStations(50)
        } catch (_: Exception) {
            emptyList()
        }
    }

    override suspend fun checkStationAvailability(station: RadioStation): Boolean {
        val url = station.urlResolved.ifBlank { station.url }
        if (url.isBlank()) return false
        return try {
            withTimeoutOrNull(6000) { smartRouter.checkStream(url) } ?: false
        } catch (_: Exception) {
            false
        }
    }
}
