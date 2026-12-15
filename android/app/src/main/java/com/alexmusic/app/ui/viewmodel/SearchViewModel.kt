package com.alexmusic.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alexmusic.app.domain.model.Track
import com.alexmusic.app.domain.repository.TrackRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val trackRepository: TrackRepository
) : ViewModel() {

    data class SearchState(
        val query: String = "",
        val isLoading: Boolean = false,
        val results: List<Track> = emptyList(),
        val isSearching: Boolean = false,
        val error: String? = null
    )

    private val _state = MutableStateFlow(SearchState())
    val state: StateFlow<SearchState> = _state.asStateFlow()

    private var searchJob: Job? = null
    private var prefetchJob: Job? = null

    // id -> готовый http-URL. Тап по такому треку стартует мгновенно.
    private val resolvedUrls = ConcurrentHashMap<String, String>()

    fun onQueryChanged(query: String) {
        _state.value = _state.value.copy(query = query)
        if (query.isBlank()) {
            _state.value = _state.value.copy(results = emptyList(), isSearching = false)
            return
        }
        // Debounce: cancel previous search, start new one after 400ms
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(400)
            performSearch(query)
        }
    }

    fun performSearch(query: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            _state.value = _state.value.copy(isSearching = true, error = null)
            try {
                val results = trackRepository.multiSearch(query, limit = 50)
                _state.value = _state.value.copy(
                    isSearching = false,
                    results = results
                )
                prefetchStreams(results)
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    isSearching = false,
                    error = e.message ?: "Search failed"
                )
            }
        }
    }

    fun clearSearch() {
        prefetchJob?.cancel()
        _state.value = SearchState()
    }

    /**
     * Заранее резолвим потоки для первых результатов, чтобы по тапу звук
     * стартовал сразу. Параллельно, в фоне, не блокируя UI.
     */
    private fun prefetchStreams(results: List<Track>) {
        prefetchJob?.cancel()
        // Параллельно, а не по одному: к моменту тапа первые строки должны быть готовы.
        prefetchJob = viewModelScope.launch {
            coroutineScope {
                results.take(8).map { track ->
                    launch {
                        if (resolvedUrls.containsKey(track.id)) return@launch
                        val ready = track.streamUrl.trim().takeIf {
                            it.startsWith("http") && !trackRepository.isPreviewStream(track)
                        }
                        if (ready != null) {
                            resolvedUrls[track.id] = ready
                            return@launch
                        }
                        val url = try {
                            withTimeoutOrNull(12_000) { trackRepository.resolveStream(track) }
                        } catch (_: Exception) {
                            null
                        }
                        if (!url.isNullOrBlank()) resolvedUrls[track.id] = url
                    }
                }
            }
        }
    }

    /** URL, который уже добыт в фоне (может быть null, если ещё не готов). */
    fun prefetchedUrl(trackId: String): String? = resolvedUrls[trackId]

    /** Применить готовый поток к треку перед воспроизведением. */
    fun withPrefetchedStream(track: Track): Track {
        val url = resolvedUrls[track.id] ?: return track
        return track.copy(streamUrl = url)
    }
}
