package com.alexmusic.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alexmusic.app.domain.model.RadioStation
import com.alexmusic.app.domain.repository.RadioRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class RadioViewModel @Inject constructor(
    private val radioRepository: RadioRepository
) : ViewModel() {

    data class RadioState(
        val isLoading: Boolean = false,
        val stations: List<RadioStation> = emptyList(),
        val searchQuery: String = "",
        val selectedGenre: String = "",
        val error: String? = null
    )

    private val _state = MutableStateFlow(RadioState())
    val state: StateFlow<RadioState> = _state.asStateFlow()

    init {
        loadTopStations()
    }

    fun loadTopStations() {
        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true, error = null)
            try {
                val stations = radioRepository.getTopStations(50)
                _state.value = _state.value.copy(
                    isLoading = false,
                    stations = stations
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    isLoading = false,
                    error = e.message ?: "Failed to load stations"
                )
            }
        }
    }

    fun searchStations(query: String) {
        _state.value = _state.value.copy(searchQuery = query, isLoading = true)
        viewModelScope.launch {
            try {
                val stations = radioRepository.searchStations(query, 30)
                _state.value = _state.value.copy(
                    isLoading = false,
                    stations = stations
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    isLoading = false,
                    error = e.message
                )
            }
        }
    }

    fun filterByGenre(genre: String) {
        _state.value = _state.value.copy(selectedGenre = genre, isLoading = true)
        viewModelScope.launch {
            try {
                val stations = radioRepository.getStationsByGenre(genre, 30)
                _state.value = _state.value.copy(
                    isLoading = false,
                    stations = stations
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    isLoading = false,
                    error = e.message
                )
            }
        }
    }
}
