package com.alexmusic.app.data.remote

import android.util.Log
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
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class YandexMusicAdapter @Inject constructor(
    private val client: OkHttpClient,
    private val json: Json
) : PlatformAdapter {

    override val source = MusicSource.YANDEX

    private val TAG = "YandexAdapter"
    private val apiBase = "https://api.music.yandex.net"
    private val proxyBase = ProxyEndpoints.BASE
    private val userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36"

    override fun isEnabled(): Boolean = true

    // ПК-прокси опционален: общий клиент ждёт коннект 20 с, и при выключенном
    // ПК каждый поход к прокси растягивался на эти 20 с. Короткие таймауты —
    // быстро падаем на прямой путь.
    private val proxyClient by lazy {
        client.newBuilder()
            .connectTimeout(1200, java.util.concurrent.TimeUnit.MILLISECONDS)
            .readTimeout(5000, java.util.concurrent.TimeUnit.MILLISECONDS)
            .callTimeout(6000, java.util.concurrent.TimeUnit.MILLISECONDS)
            .build()
    }

    // Быстрый клиент для прямых запросов к api.music.yandex.net: общий ждёт
    // коннект 20 с, из-за чего Яндекс-трек мог «висеть» вместо быстрого
    // перехода на подбор полного потока.
    private val apiClient by lazy {
        client.newBuilder()
            .connectTimeout(3000, java.util.concurrent.TimeUnit.MILLISECONDS)
            .readTimeout(6000, java.util.concurrent.TimeUnit.MILLISECONDS)
            .callTimeout(8000, java.util.concurrent.TimeUnit.MILLISECONDS)
            .build()
    }

    private data class StreamInfo(val url: String, val preview: Boolean)

    // Прямой путь первым: приложение работает без ПК. Прокси — только запас.
    override suspend fun searchTracks(query: String, limit: Int): List<Track> =
        withContext(Dispatchers.IO) {
            val direct = directSearch(query, limit)
            if (direct.isNotEmpty()) return@withContext direct
            proxySearch(query, limit)
        }

    override suspend fun getTrending(limit: Int): List<Track> =
        withContext(Dispatchers.IO) {
            val direct = directTrending(limit)
            if (direct.isNotEmpty()) return@withContext direct
            proxyTrending(limit)
        }

    // ---------------- Local proxy ----------------

    private fun proxySearch(query: String, limit: Int): List<Track> {
        return try {
            val q = URLEncoder.encode(query, "UTF-8")
            val request = Request.Builder()
                .url("$proxyBase/yandex/search?q=$q&limit=$limit")
                .header("User-Agent", userAgent)
                .build()
            proxyClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val text = response.body?.string() ?: return emptyList()
                parseProxyTracks(text, "tracks").take(limit)
            }
        } catch (e: Exception) {
            Log.d(TAG, "proxy search: ERROR ${e.message}")
            emptyList()
        }
    }

    private fun proxyTrending(limit: Int): List<Track> {
        return try {
            val request = Request.Builder()
                .url("$proxyBase/yandex/trending")
                .header("User-Agent", userAgent)
                .build()
            proxyClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val text = response.body?.string() ?: return emptyList()
                parseProxyTracks(text, "trending").take(limit)
            }
        } catch (e: Exception) {
            Log.d(TAG, "proxy trending: ERROR ${e.message}")
            emptyList()
        }
    }

    private fun parseProxyTracks(text: String, arrayKey: String): List<Track> {
        return try {
            val root = json.parseToJsonElement(text).jsonObject
            val items = root[arrayKey]?.jsonArray ?: return emptyList()
            items.mapNotNull { item ->
                val obj = item.jsonObject
                val id = obj["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val title = obj["title"]?.jsonPrimitive?.content ?: "Unknown"
                val artist = obj["artists"]?.jsonPrimitive?.content
                    ?: obj["artist"]?.jsonPrimitive?.content
                    ?: "Unknown"
                val durationMs = obj["duration_ms"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                val coverUrl = obj["cover"]?.jsonPrimitive?.content ?: ""
                val album = obj["album"]?.jsonPrimitive?.content ?: ""
                Track(
                    id = "yandex_$id",
                    title = title,
                    artist = artist,
                    album = album,
                    durationMs = durationMs,
                    coverUrl = coverUrl,
                    streamUrl = "",
                    source = MusicSource.YANDEX,
                    quality = AudioQuality.MEDIUM
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    // ---------------- Direct API fallback ----------------

    private fun directSearch(query: String, limit: Int): List<Track> {
        return try {
            val encodedQuery = URLEncoder.encode(query, "UTF-8")
            val request = Request.Builder()
                .url("$apiBase/search?text=$encodedQuery&type=track&page=0&limit=$limit")
                .header("User-Agent", userAgent)
                .header("Accept", "application/json")
                .header("Referer", "https://music.yandex.ru/")
                .build()

            apiClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val text = response.body?.string() ?: return emptyList()
                if (text.trimStart().startsWith("<")) return emptyList()
                parseYandexSearch(text).take(limit)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun directTrending(limit: Int): List<Track> {
        return try {
            val request = Request.Builder()
                .url("$apiBase/landing3/chart")
                .header("User-Agent", userAgent)
                .header("Accept", "application/json")
                .header("Referer", "https://music.yandex.ru/")
                .build()

            apiClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val text = response.body?.string() ?: return emptyList()
                if (text.trimStart().startsWith("<")) return emptyList()
                val tracks = parseYandexChart(text)
                if (tracks.isNotEmpty()) tracks.take(limit) else directSearch("популярное", limit)
            }
        } catch (_: Exception) {
            directSearch("популярное", limit)
        }
    }

    // ---------------- Stream resolution ----------------

    override suspend fun resolveStream(track: Track): String? =
        withContext(Dispatchers.IO) {
            val trackId = track.id.removePrefix("yandex_")

            // 1. Анонимный download-info: api.music.yandex.net отдаёт его без
            //    подписи. Подписанный вариант стабильно падает с 406 (секрет
            //    менялся), а тут один короткий запрос и честный флаг preview.
            val anonymous = anonymousDownloadInfo(trackId)
            if (anonymous != null && !anonymous.preview && anonymous.url.isNotBlank()) {
                val mediaUrl = resolveDownloadInfo(anonymous.url)
                if (!mediaUrl.isNullOrBlank()) return@withContext mediaUrl
            } else if (anonymous?.preview == true) {
                // Без токена Яндекс на этом треке отдаёт только превью.
                // Не выходим сразу: если ПК с сессией на месте, прокси ниже
                // достанет полный поток (его быстрый клиент падает за ~1 с).
                Log.d(TAG, "yandex $trackId preview-only анонимно, пробуем прокси")
            }

            // 2. Подписанный download-info стабильно отвечает 406 (секрет
            //    сменился), поэтому пробуем его лишь когда анонимный вообще
            //    не ответил, и не тормозим путь к прокси/альтернативе.
            if (anonymous == null) {
                val direct = directTrackStream(trackId)
                if (direct != null && !direct.preview && direct.url.isNotBlank()) {
                    val mediaUrl = resolveDownloadInfo(direct.url)
                    if (!mediaUrl.isNullOrBlank()) return@withContext mediaUrl
                }
            }

            // 2. Прокси — запас (быстрый клиент: падает за ~1 с, если ПК выключен).
            val proxied = proxyTrackStream(trackId)
            if (proxied != null) {
                if (proxied.preview || proxied.url.isBlank()) {
                    Log.d(TAG, "proxy stream for $trackId is preview=${proxied.preview}")
                    return@withContext null
                }
                val mediaUrl = resolveDownloadInfo(proxied.url)
                if (!mediaUrl.isNullOrBlank()) return@withContext mediaUrl
            }
            null
        }

    private fun proxyTrackStream(trackId: String): StreamInfo? {
        return try {
            val request = Request.Builder()
                .url("$proxyBase/yandex/track/$trackId")
                .header("User-Agent", userAgent)
                .build()
            proxyClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val text = response.body?.string() ?: return null
                if (text.trimStart().startsWith("<")) return null
                val root = json.parseToJsonElement(text).jsonObject
                val url = root["url"]?.jsonPrimitive?.content ?: ""
                val preview = root["preview"]?.jsonPrimitive?.content
                    ?.equals("true", ignoreCase = true) == true
                StreamInfo(url, preview)
            }
        } catch (e: Exception) {
            Log.d(TAG, "proxy track: ERROR ${e.message}")
            null
        }
    }

    /**
     * download-info без подписи и без качества. Работает анонимно; если у трека
     * нет полного стрима без токена, в ответе будет preview=true — тогда
     * вызывающий сразу уходит на подбор альтернативы, не теряя время.
     */
    private fun anonymousDownloadInfo(trackId: String): StreamInfo? {
        return try {
            val request = Request.Builder()
                .url("$apiBase/tracks/$trackId/download-info")
                .header("User-Agent", userAgent)
                .header("Referer", "https://music.yandex.ru/")
                .build()
            apiClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val text = response.body?.string() ?: return null
                if (text.trimStart().startsWith("<")) return null
                val root = json.parseToJsonElement(text).jsonObject
                val result = root["result"] ?: return null
                val info = (result as? kotlinx.serialization.json.JsonObject)
                    ?: ((result as? kotlinx.serialization.json.JsonArray)?.firstOrNull()
                        as? kotlinx.serialization.json.JsonObject)
                ?: return null
                val url = info["downloadInfoUrl"]?.jsonPrimitive?.content ?: ""
                val preview = info["preview"]?.jsonPrimitive?.content
                    ?.equals("true", ignoreCase = true) == true
                StreamInfo(url, preview)
            }
        } catch (e: Exception) {
            Log.d(TAG, "anonymous download-info: ${e.message}")
            null
        }
    }

    private fun directTrackStream(trackId: String): StreamInfo? {
        return try {
            val ts = System.currentTimeMillis() / 1000
            val quality = "mp3_320"
            val codecs = "mp3"
            val transport = "https"

            val secret = "7tvSmFbyf5hJnIHhCimDDD"
            val data = "$ts$trackId$quality$codecs$transport"
            val sign = hmacSign(secret, data)

            val request = Request.Builder()
                .url("$apiBase/tracks/$trackId/download-info?ts=$ts&sign=$sign&quality=$quality&format=$codecs&transport=$transport")
                .header("User-Agent", userAgent)
                .header("Referer", "https://music.yandex.ru/")
                .build()

            apiClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val text = response.body?.string() ?: return null
                if (text.trimStart().startsWith("<")) return null
                val root = json.parseToJsonElement(text).jsonObject
                val result = root["result"]
                val info = when {
                    result?.jsonObject != null -> result.jsonObject
                    result?.jsonArray != null -> result.jsonArray.firstOrNull()?.jsonObject
                    else -> null
                } ?: return null
                val url = info["downloadInfoUrl"]?.jsonPrimitive?.content ?: ""
                val preview = info["preview"]?.jsonPrimitive?.content
                    ?.equals("true", ignoreCase = true) == true
                StreamInfo(url, preview)
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Yandex returns a download-info XML; the real media URL is built from its
     * host / path / ts / s fields.
     */
    private fun resolveDownloadInfo(infoUrl: String): String? {
        return try {
            val request = Request.Builder()
                .url(infoUrl)
                .header("User-Agent", userAgent)
                .build()
            val xml = apiClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                response.body?.string() ?: return null
            }
            fun tag(name: String): String? =
                Regex("<$name>([^<]+)</$name>").find(xml)?.groupValues?.get(1)?.trim()

            val host = tag("host") ?: return null
            val path = tag("path") ?: return null
            val ts = tag("ts") ?: return null
            val s = tag("s") ?: tag("sign") ?: return null
            val region = tag("region")
            buildString {
                append("https://").append(host).append("/get-music?host=")
                    .append(URLEncoder.encode(host, "UTF-8"))
                append("&path=").append(URLEncoder.encode(path, "UTF-8"))
                append("&ts=").append(ts)
                if (!region.isNullOrBlank()) append("&region=").append(region)
                append("&s=").append(s)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun hmacSign(secret: String, data: String): String {
        val keySpec = javax.crypto.spec.SecretKeySpec(secret.toByteArray(), "HmacSHA256")
        val mac = javax.crypto.Mac.getInstance("HmacSHA256")
        mac.init(keySpec)
        val hash = mac.doFinal(data.toByteArray())
        return hash.joinToString("") { "%02x".format(it) }
    }

    // ---------------- Parsers ----------------

    private fun normalizeYandexCover(vararg candidates: String?): String {
        for (c in candidates) {
            val v = c?.trim().orEmpty()
            if (v.isNotEmpty()) return v.replace("%%", "1000x1000")
        }
        return ""
    }

    private fun parseYandexSearch(jsonText: String): List<Track> {
        return try {
            val root = json.parseToJsonElement(jsonText).jsonObject
            val result = root["result"]?.jsonObject ?: root
            val tracksObj = result["tracks"]?.jsonObject ?: return emptyList()
            val results = tracksObj["results"]?.jsonArray ?: return emptyList()

            results.mapNotNull { item ->
                val obj = item.jsonObject
                val id = obj["id"]?.jsonPrimitive?.content?.toLongOrNull() ?: return@mapNotNull null
                val title = obj["title"]?.jsonPrimitive?.content ?: "Unknown"
                val artists = obj["artists"]?.jsonArray
                val artist = artists?.firstOrNull()?.jsonObject?.get("name")?.jsonPrimitive?.content
                    ?: "Unknown"
                val album = obj["albums"]?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("title")?.jsonPrimitive?.content ?: ""
                val durationMs = obj["durationMs"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                val coverUri = normalizeYandexCover(
                    obj["coverUri"]?.jsonPrimitive?.content,
                    obj["cover"]?.jsonObject?.get("uri")?.jsonPrimitive?.content,
                    obj["items"]?.jsonArray?.firstOrNull()?.jsonObject
                        ?.get("coverUri")?.jsonPrimitive?.content,
                )

                Track(
                    id = "yandex_$id",
                    title = title,
                    artist = artist,
                    album = album,
                    durationMs = durationMs,
                    coverUrl = coverUri,
                    streamUrl = "",
                    source = MusicSource.YANDEX,
                    quality = AudioQuality.MEDIUM
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseYandexChart(jsonText: String): List<Track> {
        return try {
            val root = json.parseToJsonElement(jsonText).jsonObject
            val result = root["result"]?.jsonObject ?: root
            val chart = result["chart"]?.jsonObject ?: return emptyList()
            val tracksArray = chart["tracks"]?.jsonArray ?: return emptyList()

            tracksArray.mapNotNull { item ->
                val obj = item.jsonObject
                val trackObj = obj["track"]?.jsonObject ?: obj
                val id = trackObj["id"]?.jsonPrimitive?.content?.toLongOrNull() ?: return@mapNotNull null
                val title = trackObj["title"]?.jsonPrimitive?.content ?: "Unknown"
                val artists = trackObj["artists"]?.jsonArray
                val artist = artists?.firstOrNull()?.jsonObject?.get("name")?.jsonPrimitive?.content
                    ?: "Unknown"
                val album = trackObj["albums"]?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("title")?.jsonPrimitive?.content ?: ""
                val durationMs = trackObj["durationMs"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                val coverUri = normalizeYandexCover(
                    trackObj["coverUri"]?.jsonPrimitive?.content,
                    trackObj["cover"]?.jsonObject?.get("uri")?.jsonPrimitive?.content,
                    trackObj["items"]?.jsonArray?.firstOrNull()?.jsonObject
                        ?.get("coverUri")?.jsonPrimitive?.content,
                )

                Track(
                    id = "yandex_$id",
                    title = title,
                    artist = artist,
                    album = album,
                    durationMs = durationMs,
                    coverUrl = coverUri,
                    streamUrl = "",
                    source = MusicSource.YANDEX,
                    quality = AudioQuality.MEDIUM
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
