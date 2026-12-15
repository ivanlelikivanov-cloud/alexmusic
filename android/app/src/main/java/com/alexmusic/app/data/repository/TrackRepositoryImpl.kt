package com.alexmusic.app.data.repository

import com.alexmusic.app.data.remote.PlatformAdapter
import com.alexmusic.app.domain.model.MusicSource
import com.alexmusic.app.domain.model.Track
import com.alexmusic.app.domain.repository.StreamStatus
import com.alexmusic.app.domain.repository.TrackRepository
import com.alexmusic.app.network.SmartRouter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import android.util.Log
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Multi-source track repository.
 * Orchestrates concurrent searches across all enabled platform adapters,
 * deduplicates results, and implements smart fallback.
 */
@Singleton
class TrackRepositoryImpl @Inject constructor(
    private val adapters: List<PlatformAdapter>,
    private val smartRouter: SmartRouter
) : TrackRepository {

    private val TAG = "TrackRepo"

    private val enabledAdapters: List<PlatformAdapter>
        get() = adapters.filter { it.isEnabled() }

    override suspend fun multiSearch(query: String, limit: Int): List<Track> {
        if (query.isBlank()) return emptyList()

        val results = coroutineScope {
            enabledAdapters.map { adapter ->
                async {
                    try {
                        val t = adapter.searchTracks(query, limit / maxOf(enabledAdapters.size, 1) + 5)
                        Log.d(TAG, "search[$query] ${adapter.source.name}: ${t.size} tracks")
                        t
                    } catch (e: Exception) {
                        Log.d(TAG, "search[$query] ${adapter.source.name}: ERROR ${e.message}")
                        emptyList()
                    }
                }
            }.map { it.await() }
        }

        val allTracks = results.flatten()
        Log.d(TAG, "multiSearch[$query] total: ${allTracks.size} tracks")
        return deduplicateAndSort(allTracks).distinctBy { it.id }.take(limit)
    }

    override suspend fun search(source: String, query: String, limit: Int): List<Track> {
        val adapter = enabledAdapters.firstOrNull { it.source.name.equals(source, ignoreCase = true) }
            ?: return emptyList()
        return try {
            val t = adapter.searchTracks(query, limit)
            Log.d(TAG, "search[$source/$query]: ${t.size} tracks")
            t
        } catch (e: Exception) {
            Log.d(TAG, "search[$source/$query]: ERROR ${e.message}")
            emptyList()
        }
    }

    override suspend fun getTrending(limit: Int): List<Track> {
        Log.d(TAG, "getTrending($limit) start")
        val results = coroutineScope {
            enabledAdapters.map { adapter ->
                async {
                    try {
                        val t = adapter.getTrending(limit / maxOf(enabledAdapters.size, 1) + 5)
                        Log.d(TAG, "trending ${adapter.source.name}: ${t.size} tracks")
                        t
                    } catch (e: Exception) {
                        Log.d(TAG, "trending ${adapter.source.name}: ERROR ${e.message}")
                        emptyList()
                    }
                }
            }.map { it.await() }
        }

        val allTracks = results.flatten()
        Log.d(TAG, "getTrending total: ${allTracks.size} tracks")
        return deduplicateAndSort(allTracks).take(limit)
    }

    override suspend fun getTrendingBySource(source: String, limit: Int): List<Track> {
        val adapter = enabledAdapters.firstOrNull { it.source.name.equals(source, ignoreCase = true) }
            ?: return emptyList()
        return try {
            val t = adapter.getTrending(limit)
            Log.d(TAG, "trendingBySource[$source]: ${t.size} tracks")
            t
        } catch (e: Exception) {
            Log.d(TAG, "trendingBySource[$source]: ERROR ${e.message}")
            emptyList()
        }
    }

    private val previewMarkers = listOf(
        "audiopreview", "audio-preview", "itunes-assets", "mzstatic.com",
        "cdns-preview", "dzcdn.net", "p.scdn.co", "scdn.co", "mp3-preview",
        // Yandex download-info XML / 30 s snippet — metadata, not audio bytes.
        "file-download-info"
    )

    // Store/search pages are HTML, not audio bytes — ExoPlayer can't play them.
    private val pageMarkers = listOf(
        "music.youtube.com", "youtube.com/watch", "youtu.be/",
        "open.spotify.com/", "deezer.com/track", "deezer.com/album",
        "soundcloud.com/", "bandcamp.com/track"
    )

    // URL -> (timestamp, url). googlevideo links expire, so cached entries are
    // re-probed and dropped after 90 minutes.
    private val fullStreamCache = ConcurrentHashMap<String, Pair<Long, String>>()
    private val altSemaphore = Semaphore(3)

    override fun isPreviewStream(track: Track): Boolean = isPreviewUrl(track.streamUrl)

    override fun isPlayableStream(track: Track): Boolean = isPlayableUrl(track.streamUrl)

    private fun isPreviewUrl(url: String?): Boolean {
        val value = url?.lowercase() ?: return false
        if (value.isBlank()) return false
        return previewMarkers.any { value.contains(it) }
    }

    private fun isPlayableUrl(url: String?): Boolean {
        val value = url?.trim()?.lowercase() ?: return false
        if (!value.startsWith("http")) return false
        if (isPreviewUrl(value)) return false
        return pageMarkers.none { value.contains(it) }
    }

    // Поиск уже резолвит потоки в фоне, а тап запускал второй такой же запрос:
    // два одинаковых похода в площадку, и ждать приходилось дольше. Теперь
    // параллельные резолвы одного трека присоединяются к первому.
    private val resolveScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inflightResolves = ConcurrentHashMap<String, Deferred<String?>>()

    // Готовые URL кэшируем ненадолго: googlevideo-ссылки привязаны к IP и протухают.
    private val resolvedCache = ConcurrentHashMap<String, Pair<Long, String>>()
    private val resolvedTtlMs = 20 * 60 * 1000L

    override suspend fun resolveStream(track: Track): String? {
        val key = "${track.source.name}|${track.id}"
        resolvedCache[key]?.let { (at, url) ->
            if (System.currentTimeMillis() - at < resolvedTtlMs) return url
            resolvedCache.remove(key)
        }
        inflightResolves[key]?.let { existing ->
            return try {
                withTimeoutOrNull(60_000) { existing.await() }
            } catch (_: Exception) {
                null
            }
        }
        val deferred = resolveScope.async {
            try {
                resolveStreamUncached(track)
            } finally {
                inflightResolves.remove(key)
            }
        }
        inflightResolves[key] = deferred
        val url = try {
            withTimeoutOrNull(60_000) { deferred.await() }
        } catch (_: Exception) {
            null
        }
        if (!url.isNullOrBlank()) resolvedCache[key] = System.currentTimeMillis() to url
        return url
    }

    private suspend fun resolveStreamUncached(track: Track): String? = coroutineScope {
        // Прямой резолв и поиск полного потока по названию идут параллельно.
        // Раньше сначала ждали медленный прокси/площадку, а потом отдельно
        // искали альтернативу — это и давало 10+ секунд на трек.
        val fullAlt = async { resolveFullAlternative(track) }

        val adapter = enabledAdapters.firstOrNull { it.source == track.source }
        val direct = try {
            withTimeoutOrNull(12_000) { adapter?.resolveStream(track) }
        } catch (_: Exception) {
            null
        }
        val directAlive = isPlayableUrl(direct) && isStreamAlive(direct)
        Log.d(TAG, "resolve[${track.source}] '${track.artist} - ${track.title}' " +
            "preview=${isPreviewStream(track)} alive=$directAlive direct=${direct?.take(60) ?: "null"}")
        if (directAlive && direct != null) {
            fullAlt.cancel()
            return@coroutineScope direct
        }
        // Deezer/Spotify/iTunes дают 30-секундный превью, Яндекс/VK без прокси —
        // пусто: берём полный поток, найденный параллельно по названию.
        val full = withTimeoutOrNull(40_000) { fullAlt.await() }
        Log.d(TAG, "resolve full alt: ${full?.take(70) ?: "none"}")
        full?.takeIf { isPlayableUrl(it) }
    }

    /** googlevideo links are IP-bound; probe them with a range request. */
    private suspend fun isStreamAlive(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        if (!url.contains("googlevideo.com")) return true
        return smartRouter.checkStreamRange(url)
    }

    private suspend fun resolveFullAlternative(track: Track): String? {
        val cacheKey = "${track.source.name}|${track.id}"
        fullStreamCache[cacheKey]?.let { (at, cached) ->
            val fresh = System.currentTimeMillis() - at < 90 * 60 * 1000L
            if (fresh && isStreamAlive(cached)) return cached
            fullStreamCache.remove(cacheKey)
        }

        val title = track.title.trim()
        if (title.isBlank()) return null
        val artist = track.artist.trim()

        // Длинные «меренге-миксы» и составные названия не находятся в поиске
        // целиком. Берём основную часть до разделителя и обрезаем до разумной
        // длины — так находятся полные версии вместо "none".
        fun clean(value: String): String = value
            .substringBefore(" / ")
            .substringBefore(" | ")
            .substringBefore(" - ")
            .substringBefore(" (")
            .substringBefore(" [")
            .trim()
            .take(48)

        val cleanTitle = clean(title)
        val cleanArtist = clean(artist)

        val queries = buildList {
            if (cleanArtist.isNotBlank()) add("$cleanArtist $cleanTitle")
            if (cleanArtist.isNotBlank()) add("$artist $cleanTitle")
            if (cleanArtist.isNotBlank() && cleanTitle != title) add("$cleanArtist $title")
            add(cleanTitle)
            if (cleanTitle != title) add(title)
        }.filter { it.isNotBlank() }.distinct()

        // Только источники, которые отдают полный поток без ПК:
        // YouTube (ANDROID_VR player) и Audius. Яндекс/VK без прокси дают
        // метаданные и превью — как источники полного потока они бесполезны.
        val preferred = listOf(
            MusicSource.YOUTUBE_MUSIC, MusicSource.AUDIUS
        )
        val searchAdapters = preferred.mapNotNull { src ->
            enabledAdapters.firstOrNull { it.source == src }
        }
        if (searchAdapters.isEmpty()) return null

        for (query in queries) {
            val candidates = coroutineScope {
                searchAdapters.map { adapter ->
                    async {
                        try {
                            altSemaphore.withPermit {
                                withTimeoutOrNull(12_000) { adapter.searchTracks(query, 8) }.orEmpty()
                            }
                        } catch (_: Exception) {
                            emptyList()
                        }
                    }
                }.awaitAll().flatten()
            }
            val ranked = candidates
                .asSequence()
                .filter { !isPreviewStream(it) }
                .map { c -> c to matchScore(track, c) }
                .filter { it.second >= 0 }
                .sortedBy { it.second }
                .map { it.first }
                .distinctBy { it.id }
                .take(8)
                .toList()
            for (candidate in ranked) {
                val adapter = enabledAdapters.firstOrNull { it.source == candidate.source } ?: continue
                val url = try {
                    altSemaphore.withPermit {
                        withTimeoutOrNull(20_000) { adapter.resolveStream(candidate) }
                    }
                } catch (_: Exception) {
                    null
                }
                if (isPlayableUrl(url) && url != null && isStreamAlive(url)) {
                    Log.d(TAG, "full alt matched '${candidate.artist} - ${candidate.title}' [${candidate.source}]")
                    fullStreamCache[cacheKey] = System.currentTimeMillis() to url
                    return url
                }
            }
        }
        return null
    }

    private fun normalize(text: String): String = text.lowercase()
        .replace('ё', 'е')
        .replace(Regex("""[\(\[].*?[\)\]]"""), " ")
        .replace(Regex("""\b(feat|ft|prod|remaster|remastered|version|official|video|audio|lyrics?)\b"""), " ")
        .replace(Regex("""[^a-zа-я0-9 ]"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()

    private fun matchScore(track: Track, candidate: Track): Int {
        val wanted = normalize(track.title)
        val got = normalize(candidate.title)
        if (wanted.isBlank() || got.isBlank()) return -1
        val titleExact = got == wanted
        val titleContains = got.contains(wanted) || wanted.contains(got)
        if (!titleExact && !titleContains) return -1
        val wantedArtist = normalize(track.artist)
        val gotArtist = normalize(candidate.artist)
        val artistMatch = wantedArtist.isNotBlank() && gotArtist.isNotBlank() && (
            gotArtist.contains(wantedArtist) || wantedArtist.contains(gotArtist) ||
                gotArtist.split(" ").any { it.length > 2 && wantedArtist.contains(it) }
            )
        val durationClose = track.durationMs <= 0 || candidate.durationMs <= 0 ||
            kotlin.math.abs(candidate.durationMs - track.durationMs) <= 25_000
        return when {
            titleExact && artistMatch && durationClose -> 0
            titleExact && artistMatch -> 1
            titleExact -> 2
            titleContains && artistMatch -> 3
            else -> 4
        }
    }

    override suspend fun verifyStream(track: Track): StreamStatus {
        if (track.streamUrl.isBlank()) return StreamStatus.UNAVAILABLE
        return try {
            val reachable = withTimeoutOrNull(8000) {
                smartRouter.checkStream(track.streamUrl)
            } ?: false
            when {
                reachable -> StreamStatus.AVAILABLE
                else -> StreamStatus.UNAVAILABLE
            }
        } catch (_: Exception) {
            StreamStatus.UNKNOWN
        }
    }

    override suspend fun findAlternative(track: Track): Track? {
        // Search all OTHER adapters for the same track
        val query = "${track.artist} ${track.title}"
        val alternatives = coroutineScope {
            enabledAdapters
                .filter { it.source != track.source }
                .map { adapter ->
                    async {
                        try {
                            adapter.searchTracks(query, 5)
                        } catch (_: Exception) {
                            emptyList()
                        }
                    }
                }.map { it.await() }
        }

        val candidates = alternatives.flatten()
        // Never fall back to another 30 s preview clip.
        return candidates.firstOrNull { candidate ->
            !isPreviewStream(candidate) &&
                candidate.title.equals(track.title, ignoreCase = true) &&
                candidate.artist.equals(track.artist, ignoreCase = true)
        } ?: candidates.firstOrNull { candidate ->
            !isPreviewStream(candidate) && candidate.title.contains(track.title, ignoreCase = true)
        }
    }

    /**
     * Deduplicate by (title, artist) pair and sort by relevance heuristic.
     */
    private fun deduplicateAndSort(tracks: List<Track>): List<Track> {
        val seen = mutableSetOf<String>()
        val unique = tracks.filter { track ->
            val key = "${track.title.lowercase()}|${track.artist.lowercase()}"
            seen.add(key)
        }

        return unique.sortedByDescending { track ->
            // Relevance heuristic: prefer known quality, then shorter duration (more likely a real track)
            val qualityScore = when (track.quality) {
                com.alexmusic.app.domain.model.AudioQuality.LOSSLESS -> 4
                com.alexmusic.app.domain.model.AudioQuality.HIGH -> 3
                com.alexmusic.app.domain.model.AudioQuality.MEDIUM -> 2
                com.alexmusic.app.domain.model.AudioQuality.LOW -> 1
                else -> 0
            }
            qualityScore * 1000 + (if (track.durationMs in 10000..600000) 500 else 0)
        }
    }
}
