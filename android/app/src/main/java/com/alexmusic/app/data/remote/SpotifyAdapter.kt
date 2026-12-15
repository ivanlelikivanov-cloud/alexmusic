package com.alexmusic.app.data.remote

import com.alexmusic.app.domain.model.AudioQuality
import com.alexmusic.app.domain.model.MusicSource
import com.alexmusic.app.domain.model.Track
import com.alexmusic.app.network.ProxyEndpoints
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SpotifyAdapter @Inject constructor(
    private val client: OkHttpClient,
    private val json: Json
) : PlatformAdapter {

    override val source = MusicSource.SPOTIFY
    private val userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36"
    private val proxyBase = ProxyEndpoints.BASE

    // ПК-прокси опционален. Общий клиент ждёт коннект 20 с, и при выключенном
    // ПК каждый поход к прокси растягивался на эти 20 с — Spotify «пропадал».
    // Для прокси — короткие таймауты, чтобы быстро падать на прямой путь.
    private val proxyClient by lazy {
        client.newBuilder()
            .connectTimeout(1200, java.util.concurrent.TimeUnit.MILLISECONDS)
            .readTimeout(5000, java.util.concurrent.TimeUnit.MILLISECONDS)
            .callTimeout(6000, java.util.concurrent.TimeUnit.MILLISECONDS)
            .build()
    }

    private val trendingPlaylists = listOf(
        "37i9dQZF1DXcBWIGoYBM5M", // Today's Top Hits
        "37i9dQZF1DXa8NOEUWPn9W", // Viva Latino
        "37i9dQZF1DX0BcQWzuB7ZO"  // New Music Friday
    )

    override fun isEnabled(): Boolean = true

    override suspend fun searchTracks(query: String, limit: Int): List<Track> =
        withContext(Dispatchers.IO) {
            val viaProxy = proxySearch(query, limit)
            if (viaProxy.isNotEmpty()) return@withContext viaProxy
            try {
                val encodedQuery = java.net.URLEncoder.encode(query, "UTF-8")
                val request = Request.Builder()
                    .url("https://open.spotify.com/search/$encodedQuery")
                    .header("User-Agent", userAgent)
                    .header("Accept", "text/html,application/xhtml+xml")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use searchViaItunesDeezer(query, limit)
                    val text = response.body?.string() ?: return@use searchViaItunesDeezer(query, limit)
                    val tracks = parseSpotifySearchPage(text, limit)
                    if (tracks.isNotEmpty()) return@use tracks
                    searchViaItunesDeezer(query, limit)
                }
            } catch (_: Exception) {
                searchViaItunesDeezer(query, limit)
            }
        }

    private fun searchViaItunesDeezer(query: String, limit: Int): List<Track> {
        val tracks = mutableListOf<Track>()
        val seen = mutableSetOf<String>()

        try {
            val q = java.net.URLEncoder.encode(query, "UTF-8")
            val itRequest = Request.Builder()
                .url("https://itunes.apple.com/search?term=$q&entity=song&limit=${minOf(limit, 25)}")
                .header("User-Agent", userAgent)
                .build()
            client.newCall(itRequest).execute().use { response ->
                if (response.isSuccessful) {
                    val text = response.body?.string().orEmpty()
                    val root = json.parseToJsonElement(text).jsonObject
                    val items = root["results"]?.jsonArray
                    if (items != null) for (item in items) {
                        val obj = item.jsonObject
                        val id = obj["trackId"]?.jsonPrimitive?.content ?: continue
                        if (id in seen) continue
                        seen.add(id)
                        tracks.add(Track(
                            id = "spotify_$id",
                            title = obj["trackName"]?.jsonPrimitive?.content ?: "Unknown",
                            artist = obj["artistName"]?.jsonPrimitive?.content ?: "Unknown",
                            album = obj["collectionName"]?.jsonPrimitive?.content ?: "",
                            durationMs = obj["trackTimeMillis"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L,
                            coverUrl = (obj["artworkUrl100"]?.jsonPrimitive?.content ?: "")
                                .replace("100x100", "500x500"),
                            streamUrl = obj["previewUrl"]?.jsonPrimitive?.content ?: "",
                            source = MusicSource.SPOTIFY,
                            quality = AudioQuality.MEDIUM
                        ))
                    }
                }
            }
        } catch (_: Exception) {
        }

        if (tracks.size < limit) {
            try {
                val q = java.net.URLEncoder.encode(query, "UTF-8")
                val dzRequest = Request.Builder()
                    .url("https://api.deezer.com/search?q=$q&limit=${minOf(limit, 25)}")
                    .header("User-Agent", userAgent)
                    .build()
                client.newCall(dzRequest).execute().use { response ->
                    if (response.isSuccessful) {
                        val text = response.body?.string().orEmpty()
                        val root = json.parseToJsonElement(text).jsonObject
                        val items = root["data"]?.jsonArray
                        if (items != null) for (item in items) {
                            val obj = item.jsonObject
                            val id = obj["id"]?.jsonPrimitive?.content ?: continue
                            if (id in seen) continue
                            seen.add(id)
                            val album = obj["album"]?.jsonObject
                            tracks.add(Track(
                                id = "spotify_$id",
                                title = obj["title"]?.jsonPrimitive?.content ?: "Unknown",
                                artist = obj["artist"]?.jsonObject?.get("name")?.jsonPrimitive?.content ?: "Unknown",
                                album = album?.get("title")?.jsonPrimitive?.content ?: "",
                                durationMs = (obj["duration"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0) * 1000L,
                                coverUrl = album?.get("cover_xl")?.jsonPrimitive?.content
                                    ?: album?.get("cover_big")?.jsonPrimitive?.content ?: "",
                                streamUrl = obj["preview"]?.jsonPrimitive?.content ?: "",
                                source = MusicSource.SPOTIFY,
                                quality = AudioQuality.MEDIUM
                            ))
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        return tracks.take(limit)
    }

    override suspend fun getTrending(limit: Int): List<Track> =
        withContext(Dispatchers.IO) {
            val viaProxy = proxyTrending(limit)
            if (viaProxy.isNotEmpty()) return@withContext viaProxy
            try {
                val playlistId = trendingPlaylists.first()
                val request = Request.Builder()
                    .url("https://open.spotify.com/embed/playlist/$playlistId")
                    .header("User-Agent", userAgent)
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use emptyList()
                    val text = response.body?.string() ?: return@use emptyList()
                    val tracks = parseSpotifyEmbedPage(text, limit)
                    if (tracks.isNotEmpty()) tracks else searchTracks("top hits", limit)
                }
            } catch (_: Exception) {
                searchTracks("top hits", limit)
            }
        }

    override suspend fun resolveStream(track: Track): String? =
        withContext(Dispatchers.IO) {
            if (track.streamUrl.isNotBlank()) return@withContext track.streamUrl
            val rawId = track.id.removePrefix("spotify_")
            // Only Spotify base62 ids exist on open.spotify.com; numeric ids come
            // from the iTunes fallback and cannot be resolved here.
            if (!rawId.matches(Regex("^[A-Za-z0-9]{22}$"))) return@withContext null
            try {
                val request = Request.Builder()
                    .url("$proxyBase/spotify/track/$rawId")
                    .header("User-Agent", userAgent)
                    .build()
                proxyClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val root = json.parseToJsonElement(response.body?.string().orEmpty()).jsonObject
                    root["url"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                }
            } catch (_: Exception) {
                null
            }
        }

    // ---------------- Local proxy ----------------

    private fun proxySearch(query: String, limit: Int): List<Track> {
        return try {
            val q = java.net.URLEncoder.encode(query, "UTF-8")
            val request = Request.Builder()
                .url("$proxyBase/spotify/search?q=$q&limit=$limit")
                .header("User-Agent", userAgent)
                .build()
            proxyClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val text = response.body?.string() ?: return emptyList()
                parseProxyTracks(text).take(limit)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun proxyTrending(limit: Int): List<Track> {
        return try {
            val request = Request.Builder()
                .url("$proxyBase/spotify/trending")
                .header("User-Agent", userAgent)
                .build()
            proxyClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val text = response.body?.string() ?: return emptyList()
                parseProxyTracks(text).take(limit)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseProxyTracks(text: String): List<Track> {
        return try {
            val root = json.parseToJsonElement(text).jsonObject
            val items = root["tracks"]?.jsonArray ?: return emptyList()
            items.mapNotNull { item ->
                val obj = item.jsonObject
                val id = obj["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val title = obj["title"]?.jsonPrimitive?.content ?: "Unknown"
                val artist = obj["artist"]?.jsonPrimitive?.content ?: "Unknown"
                val album = obj["album"]?.jsonPrimitive?.content ?: ""
                val durationMs = obj["duration_ms"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                val coverUrl = obj["cover"]?.jsonPrimitive?.content ?: ""
                val stream = obj["stream"]?.jsonPrimitive?.content ?: ""
                Track(
                    id = "spotify_$id",
                    title = title,
                    artist = artist,
                    album = album,
                    durationMs = durationMs,
                    coverUrl = coverUrl,
                    streamUrl = stream,
                    source = MusicSource.SPOTIFY,
                    quality = AudioQuality.MEDIUM
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseSpotifySearchPage(html: String, limit: Int): List<Track> {
        return try {
            val tracks = mutableListOf<Track>()

            val nextDataMatch = Regex("""<script id="__NEXT_DATA__"[^>]*>(.*?)</script>""")
                .find(html)
            if (nextDataMatch != null) {
                val nextData = json.parseToJsonElement(nextDataMatch.groupValues[1]).jsonObject
                val state = nextData["props"]?.jsonObject
                    ?.get("pageProps")?.jsonObject
                    ?.get("state")?.jsonObject

                val data = state?.get("data")?.jsonObject
                val results = data?.get("results")?.jsonObject

                val tracksObj = results?.get("tracks")?.jsonObject
                val items = tracksObj?.get("items")?.jsonArray

                if (items != null) {
                    for (item in items.take(limit)) {
                        val obj = item.jsonObject
                        val id = obj["uri"]?.jsonPrimitive?.content
                            ?.removePrefix("spotify:track:") ?: continue
                        val title = obj["name"]?.jsonPrimitive?.content ?: "Unknown"
                        val artists = obj["artists"]?.jsonArray
                        val artist = artists?.firstOrNull()?.jsonObject
                            ?.get("name")?.jsonPrimitive?.content ?: "Unknown"
                        val duration = obj["duration_ms"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                        val previewUrl = obj["audioPreview"]?.jsonObject
                            ?.get("url")?.jsonPrimitive?.content
                            ?: obj["external_urls"]?.jsonObject
                                ?.get("spotify")?.jsonPrimitive?.content.orEmpty()
                        val coverUrl = obj["images"]?.jsonArray?.firstOrNull()?.jsonObject
                            ?.get("url")?.jsonPrimitive?.content
                            ?: obj["album"]?.jsonObject?.get("images")?.jsonArray
                                ?.firstOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.content ?: ""

                        tracks.add(Track(
                            id = "spotify_$id",
                            title = title,
                            artist = artist,
                            album = "",
                            durationMs = duration,
                            coverUrl = coverUrl,
                            streamUrl = "",
                            source = MusicSource.SPOTIFY,
                            quality = AudioQuality.MEDIUM
                        ))
                    }
                }
            }

            if (tracks.isEmpty()) {
                val trackPattern = Regex(""""uri":"spotify:track:([a-zA-Z0-9]+)""")
                val previewPattern = Regex(""""audioPreview":\{"url":"([^"]+)"\}""")
                val titlePattern = Regex(""""title":"([^"]+)","subtitle":"([^"]+)"""")

                val trackMatches = trackPattern.findAll(html).take(limit).toList()
                val previewMatches = previewPattern.findAll(html).toList()
                val titleMatches = titlePattern.findAll(html).toList()

                for (i in trackMatches.indices) {
                    val trackId = trackMatches[i].groupValues[1]
                    val previewUrl = if (i < previewMatches.size) previewMatches[i].groupValues[1] else ""
                    val title = if (i < titleMatches.size) titleMatches[i].groupValues[1] else "Unknown"
                    val artist = if (i < titleMatches.size) titleMatches[i].groupValues[2] else "Unknown"

                    tracks.add(Track(
                        id = "spotify_$trackId",
                        title = title,
                        artist = artist,
                        album = "",
                        durationMs = 0L,
                        coverUrl = "https://i.scdn.co/image/$trackId",
                        streamUrl = previewUrl,
                        source = MusicSource.SPOTIFY,
                        quality = if (previewUrl.isNotBlank()) AudioQuality.MEDIUM else AudioQuality.LOW
                    ))
                }
            }

            tracks
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseSpotifyEmbedPage(html: String, limit: Int): List<Track> {
        return try {
            val tracks = mutableListOf<Track>()

            val nextDataMatch = Regex("""<script id="__NEXT_DATA__"[^>]*>(.*?)</script>""")
                .find(html)
            if (nextDataMatch != null) {
                val nextData = json.parseToJsonElement(nextDataMatch.groupValues[1]).jsonObject
                val entity = nextData["props"]?.jsonObject
                    ?.get("pageProps")?.jsonObject
                    ?.get("state")?.jsonObject
                    ?.get("data")?.jsonObject
                    ?.get("entity")?.jsonObject

                val trackList = entity?.get("trackList")?.jsonArray
                if (trackList != null) {
                    for (item in trackList.take(limit)) {
                        val obj = item.jsonObject
                        val uri = obj["uri"]?.jsonPrimitive?.content ?: continue
                        val trackId = uri.removePrefix("spotify:track:")
                        val title = obj["title"]?.jsonPrimitive?.content ?: "Unknown"
                        val artist = obj["subtitle"]?.jsonPrimitive?.content ?: "Unknown"
                        val duration = obj["duration"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                        val previewUrl = obj["audioPreview"]?.jsonObject
                            ?.get("url")?.jsonPrimitive?.content ?: ""
                        val coverUrl = entity["coverArt"]?.jsonObject
                            ?.get("sources")?.jsonArray?.firstOrNull()?.jsonObject
                            ?.get("url")?.jsonPrimitive?.content ?: ""

                        tracks.add(Track(
                            id = "spotify_$trackId",
                            title = title,
                            artist = artist,
                            album = "",
                            durationMs = duration,
                            coverUrl = coverUrl,
                            streamUrl = previewUrl,
                            source = MusicSource.SPOTIFY,
                            quality = if (previewUrl.isNotBlank()) AudioQuality.MEDIUM else AudioQuality.LOW
                        ))
                    }
                }
            }

            if (tracks.isEmpty()) {
                val trackPattern = Regex(""""uri":"spotify:track:([a-zA-Z0-9]+)""")
                val previewPattern = Regex(""""audioPreview":\{"url":"([^"]+)"\}""")
                val titlePattern = Regex(""""title":"([^"]+)","subtitle":"([^"]+)"""")

                val trackMatches = trackPattern.findAll(html).take(limit).toList()
                val previewMatches = previewPattern.findAll(html).toList()
                val titleMatches = titlePattern.findAll(html).toList()

                for (i in trackMatches.indices) {
                    val trackId = trackMatches[i].groupValues[1]
                    val previewUrl = if (i < previewMatches.size) previewMatches[i].groupValues[1] else ""
                    val title = if (i < titleMatches.size) titleMatches[i].groupValues[1] else "Unknown"
                    val artist = if (i < titleMatches.size) titleMatches[i].groupValues[2] else "Unknown"

                    tracks.add(Track(
                        id = "spotify_$trackId",
                        title = title,
                        artist = artist,
                        album = "",
                        durationMs = 0L,
                        coverUrl = "",
                        streamUrl = previewUrl,
                        source = MusicSource.SPOTIFY,
                        quality = if (previewUrl.isNotBlank()) AudioQuality.MEDIUM else AudioQuality.LOW
                    ))
                }
            }

            tracks
        } catch (_: Exception) {
            emptyList()
        }
    }
}
