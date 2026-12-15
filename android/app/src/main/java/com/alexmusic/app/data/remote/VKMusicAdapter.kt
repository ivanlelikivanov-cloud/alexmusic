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
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.OkHttpClient
import okhttp3.Request
import android.util.Log
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VKMusicAdapter @Inject constructor(
    private val client: OkHttpClient,
    private val json: Json
) : PlatformAdapter {

    override val source = MusicSource.VK
    private val TAG = "VKMusicAdapter"

    private val apiBase = "https://api.vk.com/method"
    private val proxyBase = ProxyEndpoints.BASE
    private val apiVersion = "5.199"
    private val desktopUA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36"
    private val mobileUA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Mobile Safari/537.36"

    private val cookieStore = ConcurrentHashMap<String, MutableList<Cookie>>()
    private val cookieJar = object : CookieJar {
        override fun saveFromResponse(url: okhttp3.HttpUrl, cookies: List<Cookie>) {
            val key = url.host
            val list = cookieStore.getOrPut(key) { mutableListOf() }
            list.removeAll { c -> cookies.any { it.name == c.name && it.domain == c.domain } }
            list.addAll(cookies)
        }
        override fun loadForRequest(url: okhttp3.HttpUrl): List<Cookie> {
            return cookieStore[url.host]?.filter { it.matches(url) } ?: emptyList()
        }
    }
    private val sessionClient by lazy {
        client.newBuilder().cookieJar(cookieJar).build()
    }

    // ПК-прокси опционален: общий клиент ждёт коннект 20 с, и при выключенном
    // ПК каждый поход к прокси растягивался на эти 20 с. Короткие таймауты —
    // быстро падаем на следующий путь.
    private val proxyClient by lazy {
        client.newBuilder()
            .connectTimeout(1200, java.util.concurrent.TimeUnit.MILLISECONDS)
            .readTimeout(5000, java.util.concurrent.TimeUnit.MILLISECONDS)
            .callTimeout(6000, java.util.concurrent.TimeUnit.MILLISECONDS)
            .build()
    }

    override fun isEnabled(): Boolean = true

    // Без ПК: сначала прямой API, затем веб-парсинг vk.com (полные треки),
    // прокси — только запас, iTunes/Deezer — последний рубеж.
    override suspend fun searchTracks(query: String, limit: Int): List<Track> =
        withContext(Dispatchers.IO) {
            Log.d(TAG, "searchTracks($query, $limit)")
            val tracks = searchViaApi(query, limit)
            if (tracks.isNotEmpty()) {
                Log.d(TAG, "search: ${tracks.size} via API")
                return@withContext tracks
            }
            val viaProxy = searchViaProxy(query, limit)
            if (viaProxy.isNotEmpty()) {
                Log.d(TAG, "search: ${viaProxy.size} via proxy")
                return@withContext viaProxy
            }
            // Веб-страница VK без логина отдаёт пусто: в 1 МБ HTML нет ни одного
            // mp3, а access_token со страницы невалиден. Дёргаем только в конце.
            val webTracks = searchViaWeb(query, limit)
            Log.d(TAG, "search: ${webTracks.size} via web")
            if (webTracks.isNotEmpty()) return@withContext webTracks
            val fallback = searchViaItunesDeezer(query, limit)
            Log.d(TAG, "search: ${fallback.size} via itunes/deezer")
            fallback
        }

    override suspend fun getTrending(limit: Int): List<Track> =
        withContext(Dispatchers.IO) {
            Log.d(TAG, "getTrending($limit)")
            val tracks = searchViaApi("популярное", limit)
            if (tracks.isNotEmpty()) {
                Log.d(TAG, "trending: ${tracks.size} via API")
                return@withContext tracks
            }
            val viaProxy = trendingViaProxy(limit)
            if (viaProxy.isNotEmpty()) {
                Log.d(TAG, "trending: ${viaProxy.size} via proxy")
                return@withContext viaProxy
            }
            val webTracks = searchViaWeb("популярное", limit)
            Log.d(TAG, "trending: ${webTracks.size} via web")
            if (webTracks.isNotEmpty()) return@withContext webTracks
            val fallback = searchViaItunesDeezer("популярное", limit)
            Log.d(TAG, "trending: ${fallback.size} via itunes/deezer")
            fallback
        }

    private fun searchViaProxy(query: String, limit: Int): List<Track> {
        return try {
            val q = java.net.URLEncoder.encode(query, "UTF-8")
            val request = Request.Builder()
                .url("$proxyBase/vk/search?q=$q&limit=$limit")
                .header("User-Agent", desktopUA)
                .build()
            proxyClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val text = response.body?.string() ?: return emptyList()
                parseProxyTracks(text).take(limit)
            }
        } catch (e: Exception) {
            Log.d(TAG, "proxy search: ERROR ${e.message}")
            emptyList()
        }
    }

    private fun trendingViaProxy(limit: Int): List<Track> {
        return try {
            val request = Request.Builder()
                .url("$proxyBase/vk/popular")
                .header("User-Agent", desktopUA)
                .build()
            proxyClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val text = response.body?.string() ?: return emptyList()
                parseProxyTracks(text).take(limit)
            }
        } catch (e: Exception) {
            Log.d(TAG, "proxy trending: ERROR ${e.message}")
            emptyList()
        }
    }

    private fun parseProxyTracks(text: String): List<Track> {
        return try {
            val root = json.parseToJsonElement(text).jsonObject
            val items = root["tracks"]?.jsonArray ?: return emptyList()
            items.mapNotNull { item ->
                val obj = item.jsonObject
                val rawId = obj["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val owner = obj["owner_id"]?.jsonPrimitive?.content
                val numericOwner = owner?.toLongOrNull()
                val trackId = if (numericOwner != null && numericOwner != -1L) {
                    "vk_${numericOwner}_$rawId"
                } else {
                    "vk_$rawId"
                }
                val title = obj["title"]?.jsonPrimitive?.content ?: "Unknown"
                val artist = obj["artist"]?.jsonPrimitive?.content ?: "Unknown"
                val album = obj["album"]?.jsonPrimitive?.content ?: ""
                val durationMs = (obj["duration"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L) * 1000L
                val coverUrl = obj["cover"]?.jsonPrimitive?.content ?: ""
                val url = obj["url"]?.jsonPrimitive?.content ?: ""
                Track(
                    id = trackId,
                    title = title,
                    artist = artist,
                    album = album,
                    durationMs = durationMs,
                    coverUrl = coverUrl,
                    streamUrl = url,
                    source = MusicSource.VK,
                    quality = AudioQuality.MEDIUM
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun searchViaItunesDeezer(query: String, limit: Int): List<Track> {
        val tracks = mutableListOf<Track>()
        val seen = mutableSetOf<String>()

        try {
            val q = java.net.URLEncoder.encode(query, "UTF-8")
            val request = Request.Builder()
                .url("https://itunes.apple.com/search?term=$q&entity=song&limit=${minOf(limit, 25)}")
                .header("User-Agent", desktopUA)
                .build()
            client.newCall(request).execute().use { response ->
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
                            id = "vk_$id",
                            title = obj["trackName"]?.jsonPrimitive?.content ?: "Unknown",
                            artist = obj["artistName"]?.jsonPrimitive?.content ?: "Unknown",
                            album = obj["collectionName"]?.jsonPrimitive?.content ?: "",
                            durationMs = obj["trackTimeMillis"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L,
                            coverUrl = (obj["artworkUrl100"]?.jsonPrimitive?.content ?: "")
                                .replace("100x100", "500x500"),
                            streamUrl = obj["previewUrl"]?.jsonPrimitive?.content ?: "",
                            source = MusicSource.VK,
                            quality = AudioQuality.MEDIUM
                        ))
                    }
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "itunes error: ${e.message}")
        }

        if (tracks.size < limit) {
            try {
                val q = java.net.URLEncoder.encode(query, "UTF-8")
                val request = Request.Builder()
                    .url("https://api.deezer.com/search?q=$q&limit=${minOf(limit, 25)}")
                    .header("User-Agent", desktopUA)
                    .build()
                client.newCall(request).execute().use { response ->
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
                                id = "vk_$id",
                                title = obj["title"]?.jsonPrimitive?.content ?: "Unknown",
                                artist = obj["artist"]?.jsonObject?.get("name")?.jsonPrimitive?.content ?: "Unknown",
                                album = album?.get("title")?.jsonPrimitive?.content ?: "",
                                durationMs = (obj["duration"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0) * 1000L,
                                coverUrl = album?.get("cover_xl")?.jsonPrimitive?.content
                                    ?: album?.get("cover_big")?.jsonPrimitive?.content ?: "",
                                streamUrl = obj["preview"]?.jsonPrimitive?.content ?: "",
                                source = MusicSource.VK,
                                quality = AudioQuality.MEDIUM
                            ))
                        }
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "deezer error: ${e.message}")
            }
        }

        return tracks.take(limit)
    }

    override suspend fun resolveStream(track: Track): String? =
        withContext(Dispatchers.IO) {
            if (track.streamUrl.isNotBlank()) return@withContext track.streamUrl
            val parts = track.id.removePrefix("vk_").split("_")
            // Веб-треки приходят с одним id (без owner_id) — тогда резолвим по нему,
            // полный поток дальше подберёт resolveFullAlternative.
            val path = when (parts.size) {
                2 -> "$proxyBase/vk/track/${parts[0]}/${parts[1]}"
                1 -> "$proxyBase/vk/track/${parts[0]}"
                else -> return@withContext null
            }
            try {
                val request = Request.Builder()
                    .url(path)
                    .header("User-Agent", desktopUA)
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

    private fun searchViaApi(query: String, limit: Int): List<Track> {
        return try {
            val encodedQuery = java.net.URLEncoder.encode(query, "UTF-8")
            val url = "$apiBase/audio.search?q=$encodedQuery&count=$limit&v=$apiVersion&filter=2"
            val request = Request.Builder().url(url)
                .header("User-Agent", desktopUA)
                .header("Accept", "application/json")
                .header("Referer", "https://vk.com/")
                .build()
            client.newCall(request).execute().use { response ->
                Log.d(TAG, "API q=$query: HTTP ${response.code}")
                if (!response.isSuccessful) return@use emptyList()
                val text = response.body?.string() ?: return@use emptyList()
                val tracks = parseVkTracks(text)
                Log.d(TAG, "API q=$query: ${tracks.size} tracks")
                tracks
            }
        } catch (e: Exception) {
            Log.d(TAG, "API error: ${e.message}")
            emptyList()
        }
    }

    private fun searchViaWeb(query: String, limit: Int): List<Track> {
        return try {
            val desktopTracks = fetchVkWeb("https://vk.com", desktopUA, query, limit)
            if (desktopTracks.isNotEmpty()) {
                Log.d(TAG, "Web (desktop): ${desktopTracks.size} tracks")
                return desktopTracks
            }
            val mobileTracks = fetchVkWeb("https://m.vk.com", mobileUA, query, limit)
            Log.d(TAG, "Web (mobile): ${mobileTracks.size} tracks")
            mobileTracks
        } catch (e: Exception) {
            Log.d(TAG, "Web error: ${e.message}")
            emptyList()
        }
    }

    private fun fetchVkWeb(baseUrl: String, ua: String, query: String, limit: Int): List<Track> {
        val encodedQuery = java.net.URLEncoder.encode(query, "UTF-8")
        val searchUrl = "$baseUrl/audio/search?q=$encodedQuery"
        val request = Request.Builder()
            .url(searchUrl)
            .header("User-Agent", ua)
            .header("Accept", "text/html,application/xhtml+xml,application/json")
            .header("Referer", "$baseUrl/")
            .build()
        return sessionClient.newCall(request).execute().use { response ->
            Log.d(TAG, "fetchWeb $searchUrl: HTTP ${response.code}")
            if (!response.isSuccessful) return@use emptyList()
            val text = response.body?.string() ?: return@use emptyList()
            Log.d(TAG, "fetchWeb body: ${text.length} bytes")
            parseVkWebJson(text, limit)
        }
    }

    private fun parseVkWebPage(html: String, limit: Int): List<Track> {
        return try {
            val tracks = mutableListOf<Track>()

            val audioPattern = Regex("""\{"id":(\d+),"owner_id":(\d+),"text":"([^"]+)","artist":"([^"]+)"[^}]*"duration":(\d+)[^}]*"url":"([^"]+)"""")
            for (m in audioPattern.findAll(html).take(limit)) {
                val id = m.groupValues[1]
                val title = m.groupValues[3]
                val artist = m.groupValues[4]
                val duration = m.groupValues[5].toLongOrNull() ?: 0L
                val url = m.groupValues[6]
                if (title.isNotBlank() && artist.isNotBlank()) {
                    tracks.add(Track(
                        id = "vk_${id}", title = title, artist = artist,
                        album = "", durationMs = duration * 1000L,
                        coverUrl = "", streamUrl = url,
                        source = MusicSource.VK,
                        quality = if (url.isNotBlank()) AudioQuality.MEDIUM else AudioQuality.UNKNOWN
                    ))
                }
            }

            if (tracks.isEmpty()) {
                val altPattern = Regex("""\{"id":(\d+),"aid":(\d+),"name":"([^"]+)","artist":"([^"]+)"[^}]*"duration":(\d+)"""")
                for (m in altPattern.findAll(html).take(limit)) {
                    val id = m.groupValues[1]
                    val title = m.groupValues[3]
                    val artist = m.groupValues[4]
                    val duration = m.groupValues[5].toLongOrNull() ?: 0L
                    tracks.add(Track(
                        id = "vk_$id", title = title, artist = artist,
                        album = "", durationMs = duration * 1000L,
                        coverUrl = "", streamUrl = "",
                        source = MusicSource.VK,
                        quality = AudioQuality.MEDIUM
                    ))
                }
            }

            Log.d(TAG, "parseVkWebPage: ${tracks.size} tracks from ${html.length} bytes")
            tracks
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * VK отдаёт SPA-страницу: реальные mp3-ссылки и метаданные лежат в JSON
     * внутри HTML, порядок полей произвольный. Цепляемся за URL трека и тянем
     * поля из того же объекта рядом. Старый жёсткий regex давал 0 из 223 КБ.
     */
    private fun parseVkWebJson(html: String, limit: Int): List<Track> {
        val tracks = mutableListOf<Track>()
        val seen = mutableSetOf<String>()
        try {
            val urlRegex = Regex("\"url\":\"(https:[^\"]+?\\.(?:mp3|m4a|aac)[^\"]*)\"")
            for (m in urlRegex.findAll(html)) {
                if (tracks.size >= limit) break
                val url = m.groupValues[1].replace("\\/", "/")
                if (!seen.add(url)) continue
                val window = html.substring(maxOf(0, m.range.first - 1500), m.range.last + 1)
                val artist = vkField(window, "artist") ?: vkField(window, "performer") ?: continue
                val title = vkField(window, "title") ?: vkField(window, "text") ?: continue
                val duration = Regex("\"duration\":(\\d+)").find(window)
                    ?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                val id = Regex("\"id\":(\\d+)").find(window)?.groupValues?.get(1)
                    ?: url.hashCode().toString()
                tracks.add(
                    Track(
                        id = "vk_$id", title = title, artist = artist,
                        album = "", durationMs = duration * 1000L,
                        coverUrl = "", streamUrl = url,
                        source = MusicSource.VK,
                        quality = AudioQuality.MEDIUM
                    )
                )
            }
            Log.d(TAG, "parseVkWebJson: ${tracks.size} tracks from ${html.length} bytes")
        } catch (e: Exception) {
            Log.d(TAG, "parseVkWebJson error: ${e.message}")
        }
        if (tracks.isNotEmpty()) return tracks
        return parseVkWebPage(html, limit)
    }

    private fun vkField(s: String, name: String): String? {
        val m = Regex("\"$name\":\"((?:[^\"\\\\]|\\\\.)*)\"").find(s) ?: return null
        return m.groupValues[1]
            .replace("\\\"", "\"")
            .replace("\\/", "/")
            .replace("\\\\", "\\")
            .takeIf { it.isNotBlank() }
    }

    private fun parseVkTracks(jsonText: String): List<Track> {
        return try {
            val root = json.parseToJsonElement(jsonText).jsonObject
            val error = root["error"]?.jsonObject
            if (error != null) {
                Log.d(TAG, "API error: ${error["error_code"]?.jsonPrimitive?.content} - ${error["error_msg"]?.jsonPrimitive?.content}")
                return emptyList()
            }
            val response = root["response"]?.jsonObject ?: return emptyList()
            val items = response["items"]?.jsonArray ?: return emptyList()
            items.mapNotNull { item ->
                val obj = item.jsonObject
                val id = obj["id"]?.jsonPrimitive?.content
                    ?: obj["aid"]?.jsonPrimitive?.content
                    ?: return@mapNotNull null
                val title = obj["name"]?.jsonPrimitive?.content ?: "Unknown"
                val artist = obj["artist"]?.jsonPrimitive?.content ?: "Unknown"
                val duration = obj["duration"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0
                val url = obj["url"]?.jsonPrimitive?.content ?: ""
                val cover = obj["album"]?.jsonObject?.get("cover")?.jsonObject
                    ?.get("photo_120")?.jsonPrimitive?.content
                    ?: obj["album"]?.jsonObject?.get("cover")?.jsonObject
                        ?.get("photo_135")?.jsonPrimitive?.content
                    ?: ""
                Track(
                    id = "vk_$id", title = title, artist = artist,
                    album = obj["album"]?.jsonObject?.get("title")?.jsonPrimitive?.content ?: "",
                    durationMs = duration.toLong() * 1000L,
                    coverUrl = cover, streamUrl = url,
                    source = MusicSource.VK,
                    quality = if (url.isNotBlank()) AudioQuality.MEDIUM else AudioQuality.UNKNOWN
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
