package com.alexmusic.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alexmusic.app.data.local.dao.FavoriteTrackDao
import com.alexmusic.app.data.local.dao.HistoryDao
import com.alexmusic.app.data.local.dao.PlaylistDao
import com.alexmusic.app.data.local.dao.PlaylistTrackDao
import com.alexmusic.app.data.local.entity.FavoriteTrackEntity
import com.alexmusic.app.data.local.entity.HistoryEntity
import com.alexmusic.app.data.local.entity.PlaylistEntity
import com.alexmusic.app.data.local.entity.PlaylistTrackEntity
import com.alexmusic.app.domain.model.MusicSource
import com.alexmusic.app.domain.model.Track
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val favoriteDao: FavoriteTrackDao,
    private val historyDao: HistoryDao,
    private val playlistDao: PlaylistDao,
    private val playlistTrackDao: PlaylistTrackDao
) : ViewModel() {

    data class LibraryState(
        val favorites: List<Track> = emptyList(),
        val history: List<Track> = emptyList(),
        val playlists: List<PlaylistEntity> = emptyList(),
        val selectedTab: Tab = Tab.FAVORITES
    )

    enum class Tab { FAVORITES, HISTORY, PLAYLISTS }

    private val _state = MutableStateFlow(LibraryState())
    val state: StateFlow<LibraryState> = _state.asStateFlow()

    init {
        observeFavorites()
        observeHistory()
        observePlaylists()
    }

    private fun observeFavorites() {
        viewModelScope.launch {
            favoriteDao.getAll().collectLatest { entities ->
                _state.value = _state.value.copy(
                    // distinctBy: одна и та же строка в списке не должна давать
                    // два одинаковых ключа в LazyColumn (иначе краш).
                    favorites = entities.map { it.toTrack() }.distinctBy { it.id }
                )
            }
        }
    }

    private fun observeHistory() {
        viewModelScope.launch {
            historyDao.getRecent(100).collectLatest { entities ->
                _state.value = _state.value.copy(
                    // История хранит каждое прослушивание отдельной строкой,
                    // поэтому один трек может прийти несколько раз. LazyColumn
                    // падал с «Key ... was already used» — оставляем последний.
                    history = entities.map { it.toTrack() }.distinctBy { it.id }
                )
            }
        }
    }

    private fun observePlaylists() {
        viewModelScope.launch {
            playlistDao.getAll().collectLatest { playlists ->
                _state.value = _state.value.copy(playlists = playlists)
            }
        }
    }

    fun setTab(tab: Tab) {
        _state.value = _state.value.copy(selectedTab = tab)
    }

    fun toggleFavorite(track: Track) {
        viewModelScope.launch {
            val existing = favoriteDao.getById(track.id)
            if (existing != null) {
                favoriteDao.remove(existing)
            } else {
                favoriteDao.add(track.toFavoriteEntity())
            }
        }
    }

    fun isFavorite(trackId: String): Boolean {
        return _state.value.favorites.any { it.id == trackId }
    }

    fun addToHistory(track: Track, positionMs: Long = 0L) {
        viewModelScope.launch {
            historyDao.add(
                HistoryEntity(
                    trackId = track.id,
                    title = track.title,
                    artist = track.artist,
                    album = track.album,
                    coverUrl = track.coverUrl,
                    streamUrl = track.streamUrl,
                    source = track.source.name,
                    positionMs = positionMs
                )
            )
        }
    }

    fun createPlaylist(name: String, description: String = "") {
        viewModelScope.launch {
            val playlist = PlaylistEntity(
                id = UUID.randomUUID().toString(),
                name = name,
                description = description
            )
            playlistDao.add(playlist)
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            playlistTrackDao.removeByPlaylist(playlistId)
            playlistDao.getById(playlistId)?.let { playlistDao.remove(it) }
        }
    }

    fun addToPlaylist(playlistId: String, track: Track) {
        viewModelScope.launch {
            val count = playlistTrackDao.getByPlaylistList(playlistId).size
            val entity = PlaylistTrackEntity(
                id = UUID.randomUUID().toString(),
                playlistId = playlistId,
                trackId = track.id,
                title = track.title,
                artist = track.artist,
                album = track.album,
                coverUrl = track.coverUrl,
                streamUrl = track.streamUrl,
                source = track.source.name,
                durationMs = track.durationMs,
                position = count
            )
            playlistTrackDao.add(entity)
        }
    }

    fun getPlaylistTracks(playlistId: String): kotlinx.coroutines.flow.Flow<List<Track>> {
        return playlistTrackDao.getByPlaylist(playlistId).map { entities ->
            entities.map { it.toTrack() }
        }
    }

    // --- Mappers ---

    private fun FavoriteTrackEntity.toTrack(): Track = Track(
        id = trackId,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        coverUrl = coverUrl,
        streamUrl = streamUrl,
        source = runCatching { MusicSource.valueOf(source) }.getOrDefault(MusicSource.UNKNOWN)
    )

    private fun HistoryEntity.toTrack(): Track = Track(
        id = trackId,
        title = title,
        artist = artist,
        album = album,
        coverUrl = coverUrl,
        streamUrl = streamUrl,
        source = runCatching { MusicSource.valueOf(source) }.getOrDefault(MusicSource.UNKNOWN)
    )

    private fun PlaylistTrackEntity.toTrack(): Track = Track(
        id = trackId,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        coverUrl = coverUrl,
        streamUrl = streamUrl,
        source = runCatching { MusicSource.valueOf(source) }.getOrDefault(MusicSource.UNKNOWN)
    )

    private fun Track.toFavoriteEntity(): FavoriteTrackEntity = FavoriteTrackEntity(
        trackId = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        coverUrl = coverUrl,
        streamUrl = streamUrl,
        source = source.name,
        quality = quality.name
    )
}
