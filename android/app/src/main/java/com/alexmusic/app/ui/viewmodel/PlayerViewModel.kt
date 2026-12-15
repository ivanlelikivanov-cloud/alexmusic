package com.alexmusic.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alexmusic.app.data.local.dao.FavoriteTrackDao
import com.alexmusic.app.data.local.dao.HistoryDao
import com.alexmusic.app.data.local.entity.FavoriteTrackEntity
import com.alexmusic.app.data.local.entity.HistoryEntity
import com.alexmusic.app.domain.model.Track
import com.alexmusic.app.domain.repository.TrackRepository
import com.alexmusic.app.player.PlayerManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val playerManager: PlayerManager,
    private val trackRepository: TrackRepository,
    private val historyDao: HistoryDao,
    private val favoriteDao: FavoriteTrackDao
) : ViewModel() {

    data class PlayerUiState(
        val isPlaying: Boolean = false,
        val currentTrack: Track? = null,
        val queue: List<Track> = emptyList(),
        val positionMs: Long = 0L,
        val durationMs: Long = 0L,
        val isBuffering: Boolean = false,
        val isShuffle: Boolean = false,
        val repeatMode: PlayerManager.RepeatMode = PlayerManager.RepeatMode.OFF,
        val error: String? = null,
        val isFavorite: Boolean = false,
        val favoriteIds: Set<String> = emptySet(),
        val sleepTimerMinutes: Int = 0
    )

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private var positionPollJob: Job? = null
    private var sleepTimerJob: Job? = null

    // --- Equalizer presets (gain profiles for low / mid / high) ---
    val equalizerPresets: List<String> = listOf(
        "План", "Бас", "Рок", "Джаз", "Поп", "Классика", "Электроника"
    )
    var currentPreset: Int = 0
        private set

    init {
        playerManager.initialize()
        observePlayerState()
        observeFavorites()
    }

    private fun observePlayerState() {
        viewModelScope.launch {
            playerManager.state.collect { playerState ->
                val favorites = _state.value.favoriteIds
                _state.value = PlayerUiState(
                    isPlaying = playerState.isPlaying,
                    currentTrack = playerState.currentTrack,
                    queue = playerState.queue,
                    positionMs = playerState.positionMs,
                    durationMs = playerState.durationMs,
                    isBuffering = playerState.isBuffering,
                    isShuffle = playerState.isShuffle,
                    repeatMode = playerState.repeatMode,
                    error = playerState.error,
                    isFavorite = playerState.currentTrack?.id in favorites,
                    favoriteIds = favorites,
                    sleepTimerMinutes = _state.value.sleepTimerMinutes
                )
            }
        }
    }

    private fun observeFavorites() {
        viewModelScope.launch {
            favoriteDao.getAll().collect { entities ->
                val ids = entities.map { it.trackId }.toSet()
                _state.value = _state.value.copy(
                    favoriteIds = ids,
                    isFavorite = _state.value.currentTrack?.id in ids
                )
            }
        }
    }

    fun toggleFavorite(track: Track) {
        viewModelScope.launch {
            val existing = favoriteDao.getById(track.id)
            if (existing != null) {
                favoriteDao.remove(existing)
            } else {
                favoriteDao.add(
                    FavoriteTrackEntity(
                        trackId = track.id,
                        title = track.title,
                        artist = track.artist,
                        album = track.album,
                        durationMs = track.durationMs,
                        coverUrl = track.coverUrl,
                        streamUrl = track.streamUrl,
                        source = track.source.name,
                        quality = track.quality.name
                    )
                )
            }
        }
    }

    fun play(track: Track, queue: List<Track> = emptyList()) {
        startPositionPolling()
        viewModelScope.launch {
            playerManager.play(track, queue)
            historyDao.add(
                HistoryEntity(
                    trackId = track.id,
                    title = track.title,
                    artist = track.artist,
                    album = track.album,
                    coverUrl = track.coverUrl,
                    streamUrl = track.streamUrl,
                    source = track.source.name
                )
            )
        }
    }

    fun playFromQueue(queue: List<Track>, index: Int) {
        if (index < 0 || index >= queue.size) return
        startPositionPolling()
        viewModelScope.launch {
            playerManager.play(queue[index], queue)
        }
    }

    fun togglePlayPause() = playerManager.togglePlayPause()
    fun next() = playerManager.playNext()
    fun previous() = playerManager.playPrevious()
    fun seekTo(positionMs: Long) = playerManager.seekTo(positionMs)

    fun toggleShuffle() {
        val newShuffle = !_state.value.isShuffle
        playerManager.setShuffle(newShuffle)
    }

    fun cycleRepeatMode() {
        val next = when (_state.value.repeatMode) {
            PlayerManager.RepeatMode.OFF -> PlayerManager.RepeatMode.ALL
            PlayerManager.RepeatMode.ALL -> PlayerManager.RepeatMode.ONE
            PlayerManager.RepeatMode.ONE -> PlayerManager.RepeatMode.OFF
        }
        playerManager.setRepeatMode(next)
    }

    fun addToQueue(track: Track) = playerManager.addToQueue(track)
    fun removeFromQueue(index: Int) = playerManager.removeFromQueue(index)
    fun clearError() { _state.value = _state.value.copy(error = null) }

    fun tryFallback() {
        val currentTrack = _state.value.currentTrack ?: return
        viewModelScope.launch {
            val alternative = trackRepository.findAlternative(currentTrack)
            if (alternative != null) {
                playerManager.play(alternative, _state.value.queue)
            } else {
                _state.value = _state.value.copy(
                    error = "Альтернативный источник не найден для «${currentTrack.title}»"
                )
            }
        }
    }

    // --- Sleep timer ---

    fun setSleepTimer(mins: Int) {
        sleepTimerJob?.cancel()
        _state.value = _state.value.copy(sleepTimerMinutes = mins)
        if (mins > 0) {
            sleepTimerJob = viewModelScope.launch {
                delay(mins * 60_000L)
                if (playerManager.state.value.isPlaying) {
                    playerManager.togglePlayPause()
                }
                _state.value = _state.value.copy(sleepTimerMinutes = 0)
            }
        }
    }

    // --- Equalizer (preset-based gain) ---

    fun setEqualizerPreset(index: Int) {
        currentPreset = index
        // Full implementation: apply AudioProcessor gains via ExoPlayer
        // For now the preset selection is tracked in state for UI feedback.
    }

    private fun startPositionPolling() {
        positionPollJob?.cancel()
        positionPollJob = viewModelScope.launch {
            while (true) {
                playerManager.pollPosition()
                delay(1000)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        positionPollJob?.cancel()
        sleepTimerJob?.cancel()
    }
}
