package com.alexmusic.app.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alexmusic.app.data.local.dao.FavoriteTrackDao
import com.alexmusic.app.domain.model.AudioQuality
import com.alexmusic.app.domain.model.MusicSource
import com.alexmusic.app.domain.model.Track
import com.alexmusic.app.domain.repository.TrackRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val trackRepository: TrackRepository,
    private val favoriteDao: FavoriteTrackDao,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val TAG = "HomeViewModel"

    data class HomeCollection(
        val title: String,
        val accent: Long,
        val tracks: List<Track> = emptyList()
    )

    data class HomeState(
        val isLoading: Boolean = true,
        val recommended: List<Track> = emptyList(),
        val mixedTracks: List<Track> = emptyList(),
        val vkTracks: List<Track> = emptyList(),
        val yandexTracks: List<Track> = emptyList(),
        val ytTracks: List<Track> = emptyList(),
        val spotifyTracks: List<Track> = emptyList(),
        val collections: List<HomeCollection> = emptyList(),
        val error: String? = null
    )

    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state.asStateFlow()

    private val lock = Any()
    private var loadJob: Job? = null

    private val prefs by lazy {
        context.getSharedPreferences("alexmusic_home", Context.MODE_PRIVATE)
    }

    private val collectionSpecs = listOf(
        Triple("Топ недели", 0xFF7C4DFF, "топ хиты 2026"),
        Triple("Русский рэп", 0xFF00C853, "русский рэп"),
        Triple("Электроника", 0xFF00B0FF, "electronic dance music"),
        Triple("Спокойное", 0xFFAA00FF, "chill relaxing music"),
        Triple("Тренировка", 0xFFFF6D00, "workout motivation music")
    )

    init {
        loadHome()
    }

    fun loadHome() {
        if (loadJob?.isActive == true) return
        loadJob = viewModelScope.launch {
            val cached = readCache()
            if (cached != null) {
                _state.value = cached
                Log.d(
                    TAG,
                    "cache restored: mixed=${cached.mixedTracks.size} collections=${cached.collections.size}"
                )
            } else {
                _state.value = _state.value.copy(isLoading = true, error = null)
            }

            val favorites = try {
                favoriteDao.getAll().first()
            } catch (_: Exception) {
                emptyList()
            }
            val favoriteIds = favorites.map { it.trackId }.toSet()
            val favoriteArtists = favorites
                .map { it.artist.trim() }
                .filter { it.isNotBlank() && !it.equals("Unknown", true) }
                .distinct()
                .take(3)

            coroutineScope {
                launch { loadSource("YANDEX") }
                launch { loadSource("VK") }
                launch { loadSource("YOUTUBE_MUSIC") }
                launch { loadSource("SPOTIFY") }
                launch { loadRecommended(favoriteArtists, favoriteIds) }
                for ((title, accent, query) in collectionSpecs) {
                    launch { loadCollection(title, accent, query) }
                }
            }

            synchronized(lock) {
                val cur = _state.value
                val empty = cur.mixedTracks.isEmpty() && cur.collections.all { it.tracks.isEmpty() }
                if (empty && cur.recommended.isEmpty()) {
                    _state.value = cur.copy(
                        isLoading = false,
                        error = "Нет сети — не удалось загрузить подборки"
                    )
                }
            }
            Log.d(TAG, "home refresh done")
        }
    }

    private suspend fun loadSource(source: String) {
        val tracks = fetchTrending(source, 10)
        Log.d(TAG, "section $source: ${tracks.size}")
        if (tracks.isEmpty()) return
        synchronized(lock) {
            val cur = _state.value
            val next = when (source) {
                "VK" -> cur.copy(vkTracks = tracks)
                "YANDEX" -> cur.copy(yandexTracks = tracks)
                "YOUTUBE_MUSIC" -> cur.copy(ytTracks = tracks)
                "SPOTIFY" -> cur.copy(spotifyTracks = tracks)
                else -> cur
            }
            commitLocked(next)
        }
    }

    private suspend fun loadRecommended(artists: List<String>, favoriteIds: Set<String>) {
        if (artists.isEmpty()) return
        val collected = mutableListOf<Track>()
        for (artist in artists) {
            val found = try {
                withTimeoutOrNull(8_000) { trackRepository.multiSearch(artist, 8) }.orEmpty()
            } catch (_: Exception) {
                emptyList()
            }
            collected.addAll(found.filter { it.id !in favoriteIds })
            if (collected.size >= 15) break
        }
        val picked = collected
            .distinctBy { it.title.lowercase() + "|" + it.artist.lowercase() }
            .take(15)
        Log.d(TAG, "recommended: ${picked.size}")
        if (picked.isEmpty()) return
        synchronized(lock) {
            commitLocked(_state.value.copy(recommended = picked))
        }
    }

    private suspend fun loadCollection(title: String, accent: Long, query: String) {
        val tracks = fetchCollection(query, 10)
        Log.d(TAG, "collection $title: ${tracks.size}")
        if (tracks.isEmpty()) return
        synchronized(lock) {
            val cur = _state.value
            val rest = cur.collections.filter { it.title != title }
            val merged = (rest + HomeCollection(title, accent, tracks)).sortedBy { c ->
                collectionSpecs.indexOfFirst { it.first == c.title }
            }
            commitLocked(cur.copy(collections = merged))
        }
    }

    private suspend fun fetchTrending(source: String, limit: Int): List<Track> =
        try {
            withTimeoutOrNull(7_000) { trackRepository.getTrendingBySource(source, limit) }.orEmpty()
        } catch (_: Exception) {
            emptyList()
        }

    private suspend fun fetchCollection(query: String, limit: Int): List<Track> {
        val viaYandex = try {
            withTimeoutOrNull(8_000) { trackRepository.search("YANDEX", query, limit) }.orEmpty()
        } catch (_: Exception) {
            emptyList()
        }
        if (viaYandex.isNotEmpty()) return viaYandex
        return try {
            withTimeoutOrNull(8_000) { trackRepository.search("YOUTUBE_MUSIC", query, limit) }.orEmpty()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun commitLocked(next: HomeState) {
        val withMixed = next.copy(
            mixedTracks = buildMixed(next),
            isLoading = false,
            error = null
        )
        _state.value = withMixed
        writeCache(withMixed)
    }

    private fun buildMixed(s: HomeState): List<Track> {
        val buckets = listOf(s.yandexTracks, s.vkTracks, s.ytTracks, s.spotifyTracks)
        if (buckets.all { it.isEmpty() }) return s.mixedTracks
        val out = mutableListOf<Track>()
        val seen = mutableSetOf<String>()
        var i = 0
        while (out.size < 20) {
            var added = false
            for (bucket in buckets) {
                if (i < bucket.size) {
                    val track = bucket[i]
                    if (seen.add(track.id)) {
                        out.add(track)
                        added = true
                    }
                }
                if (out.size >= 20) break
            }
            if (!added) break
            i++
        }
        return out
    }

    // ---------------- snapshot cache ----------------

    private fun writeCache(s: HomeState) {
        try {
            val root = JSONObject()
            root.put("ts", System.currentTimeMillis())
            root.put("mixed", encode(s.mixedTracks))
            root.put("vk", encode(s.vkTracks))
            root.put("yandex", encode(s.yandexTracks))
            root.put("yt", encode(s.ytTracks))
            root.put("spotify", encode(s.spotifyTracks))
            root.put("recommended", encode(s.recommended))
            val cols = JSONArray()
            for (c in s.collections) {
                val o = JSONObject()
                o.put("title", c.title)
                o.put("accent", c.accent)
                o.put("tracks", encode(c.tracks))
                cols.put(o)
            }
            root.put("collections", cols)
            prefs.edit().putString(KEY_CACHE, root.toString()).apply()
        } catch (e: Exception) {
            Log.d(TAG, "cache write: ERROR ${e.message}")
        }
    }

    private fun readCache(): HomeState? {
        return try {
            val raw = prefs.getString(KEY_CACHE, null) ?: return null
            val root = JSONObject(raw)
            val age = System.currentTimeMillis() - root.optLong("ts", 0L)
            if (age > CACHE_TTL_MS) return null
            val collections = mutableListOf<HomeCollection>()
            val arr = root.optJSONArray("collections")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    collections.add(
                        HomeCollection(
                            title = o.optString("title"),
                            accent = o.optLong("accent"),
                            tracks = decode(o.optJSONArray("tracks"))
                        )
                    )
                }
            }
            val restored = HomeState(
                isLoading = false,
                recommended = decode(root.optJSONArray("recommended")),
                mixedTracks = decode(root.optJSONArray("mixed")),
                vkTracks = decode(root.optJSONArray("vk")),
                yandexTracks = decode(root.optJSONArray("yandex")),
                ytTracks = decode(root.optJSONArray("yt")),
                spotifyTracks = decode(root.optJSONArray("spotify")),
                collections = collections
            )
            if (restored.mixedTracks.isEmpty() && restored.collections.all { it.tracks.isEmpty() }) {
                null
            } else {
                restored
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun encode(tracks: List<Track>): JSONArray {
        val arr = JSONArray()
        for (t in tracks) {
            val o = JSONObject()
            o.put("id", t.id)
            o.put("title", t.title)
            o.put("artist", t.artist)
            o.put("album", t.album)
            o.put("durationMs", t.durationMs)
            o.put("coverUrl", t.coverUrl)
            o.put("streamUrl", t.streamUrl)
            o.put("source", t.source.name)
            o.put("quality", t.quality.name)
            arr.put(o)
        }
        return arr
    }

    private fun decode(arr: JSONArray?): List<Track> {
        if (arr == null) return emptyList()
        val out = mutableListOf<Track>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id")
            if (id.isBlank()) continue
            val source = runCatching { MusicSource.valueOf(o.optString("source")) }.getOrNull() ?: continue
            val quality = runCatching { AudioQuality.valueOf(o.optString("quality")) }.getOrNull()
                ?: AudioQuality.UNKNOWN
            out.add(
                Track(
                    id = id,
                    title = o.optString("title"),
                    artist = o.optString("artist"),
                    album = o.optString("album"),
                    durationMs = o.optLong("durationMs"),
                    coverUrl = o.optString("coverUrl"),
                    streamUrl = o.optString("streamUrl"),
                    source = source,
                    quality = quality
                )
            )
        }
        return out
    }

    private companion object {
        const val KEY_CACHE = "home_snapshot_v2"
        const val CACHE_TTL_MS = 6 * 60 * 60 * 1000L
    }
}
