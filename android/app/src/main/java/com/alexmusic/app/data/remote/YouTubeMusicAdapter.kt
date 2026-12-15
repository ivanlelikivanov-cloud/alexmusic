package com.alexmusic.app.data.remote

import com.alexmusic.app.domain.model.AudioQuality
import com.alexmusic.app.domain.model.MusicSource
import com.alexmusic.app.domain.model.Track
import com.alexmusic.app.network.ProxyEndpoints
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import android.util.Log
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class YouTubeMusicAdapter @Inject constructor(
    private val client: OkHttpClient,
    private val json: Json
) : PlatformAdapter {

    override val source = MusicSource.YOUTUBE_MUSIC

    private val TAG = "YouTubeAdapter"
    private val baseUrl = "https://www.youtube.com/youtubei/v1"
    private val proxyBase = ProxyEndpoints.BASE
    private val ytHosts = listOf(
        "https://www.youtube.com/youtubei/v1",
        "https://music.youtube.com/youtubei/v1"
    )
    private val apiKey = "AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8"
    private val userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36"

    private val dnsCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Array<java.net.InetAddress>, Long>>()

    // YouTube привязывает anti-bot проверку к visitor/session. Сохраняем свежий
    // visitorData из любого ответа (search/player) и шлём его в player, чтобы
    // снизить частоту LOGIN_REQUIRED ("Sign in to confirm you're not a bot").
    @Volatile
    private var visitorData: String? = null

    private fun captureVisitor(root: JsonObject) {
        try {
            val vd = root["responseContext"]?.jsonObject
                ?.get("visitorData")?.jsonPrimitive?.content
                ?: root["visitorData"]?.jsonPrimitive?.content
            if (!vd.isNullOrBlank()) visitorData = vd
        } catch (_: Exception) {
        }
    }

    private val ytHttpClient: OkHttpClient by lazy {
        client.newBuilder()
            .connectTimeout(5, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(9, java.util.concurrent.TimeUnit.SECONDS)
            .writeTimeout(9, java.util.concurrent.TimeUnit.SECONDS)
            .callTimeout(11, java.util.concurrent.TimeUnit.SECONDS)
            .dns(object : okhttp3.Dns {
                override fun lookup(hostname: String): List<java.net.InetAddress> =
                    resolveWithDnsFallback(hostname).toList()
            })
            .build()
    }

    // The proxy runs yt-dlp first (4-20 s per video), so the default 11 s timeout
    // cuts off perfectly good stream resolutions.
    private val ytStreamClient: OkHttpClient by lazy {
        ytHttpClient.newBuilder()
            .readTimeout(45, java.util.concurrent.TimeUnit.SECONDS)
            .callTimeout(50, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    }

    // Ответ player — около 600 КБ JSON: 9 с не хватает, поэтому отдельный клиент.
    private val ytPlayerClient: OkHttpClient by lazy {
        ytHttpClient.newBuilder()
            .readTimeout(25, java.util.concurrent.TimeUnit.SECONDS)
            .callTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    }

    // Прокси — необязательный ускоритель: если ПК выключен, не ждём 5 с.
    private val proxyStreamClient: OkHttpClient by lazy {
        ytHttpClient.newBuilder()
            .connectTimeout(1500, java.util.concurrent.TimeUnit.MILLISECONDS)
            .readTimeout(4, java.util.concurrent.TimeUnit.SECONDS)
            .callTimeout(5, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    }

    private fun resolveWithDnsFallback(hostname: String): Array<java.net.InetAddress> {
        val cached = dnsCache[hostname]
        if (cached != null && System.currentTimeMillis() - cached.second < 600_000L) {
            return cached.first
        }

        val resolved = mutableListOf<java.net.InetAddress>()
        // Системный DNS первым — на телефоне без ПК он отвечает мгновенно.
        // DoH (http://8.8.8.8) остаётся запасным: он может висеть секундами.
        try {
            resolved.addAll(java.net.InetAddress.getAllByName(hostname))
        } catch (_: Exception) {
        }

        if (resolved.isEmpty()) {
            for (ip in hardcodedIps(hostname)) {
                try {
                    resolved.add(java.net.InetAddress.getByName(ip))
                } catch (_: Exception) {
                }
            }
        }

        if (resolved.isEmpty()) {
            for (server in listOf("8.8.8.8", "1.1.1.1")) {
                try {
                    val conn = java.net.URL("http://$server/resolve?name=$hostname&type=A")
                        .openConnection() as java.net.HttpURLConnection
                    conn.connectTimeout = 3000
                    conn.readTimeout = 3000
                    val text = conn.getInputStream().bufferedReader().use { it.readText() }
                    val answers = json.parseToJsonElement(text).jsonObject["Answer"]?.jsonArray
                    if (answers != null) {
                        for (answer in answers) {
                            val data = answer.jsonObject["data"]?.jsonPrimitive?.content ?: continue
                            resolved.add(java.net.InetAddress.getByName(data))
                        }
                    }
                    if (resolved.isNotEmpty()) break
                } catch (_: Exception) {
                }
            }
        }

        if (resolved.isEmpty()) resolved.add(java.net.InetAddress.getByName("142.250.185.78"))

        val array = resolved.toTypedArray()
        dnsCache[hostname] = array to System.currentTimeMillis()
        Log.d(TAG, "dns $hostname -> ${array.joinToString { it.hostAddress }}")
        return array
    }

    private fun hardcodedIps(hostname: String): List<String> = when {
        hostname.endsWith("youtube.com") -> listOf(
            "142.250.185.78",
            "172.217.16.142",
            "142.250.72.14",
            "216.58.206.46"
        )
        hostname.endsWith("googlevideo.com") -> listOf(
            "142.250.185.78",
            "172.217.16.142",
            "142.250.72.14"
        )
        else -> emptyList()
    }

    // clientName, clientVersion, X-YouTube-Client-Name id
    private val ytClients = listOf(
        Triple("ANDROID_VR", "1.60.50", "28"),
        Triple("MWEB", "2.20240901.00.00", "2"),
        Triple("TVHTML5_SIMPLY_EMBEDDED_PLAYER", "2.0", "85"),
        Triple("ANDROID", "19.09.37", "3"),
        Triple("IOS", "19.09.3", "5"),
        Triple("WEB_EMBEDDED_PLAYER", "1.20240901.00.00", "56")
    )

    private fun clientUserAgent(clientName: String): String = when (clientName) {
        "ANDROID_VR" -> "com.google.android.apps.youtube.vr.oculus/1.60.50 (Linux; U; Android 12; en_US)"
        "ANDROID" -> "com.google.android.youtube/19.09.37 (Linux; U; Android 11) gzip"
        "IOS" -> "com.google.ios.youtube/19.09.3 (iPhone14,3; U; CPU iOS 17_1_1 like Mac OS X)"
        "TVHTML5_SIMPLY_EMBEDDED_PLAYER" -> "Mozilla/5.0 (PlayStation; PlayStation 4/12.00) AppleWebKit/605.1.15 (KHTML, like Gecko)"
        "MWEB" -> "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Mobile Safari/537.36,gzip(gfe)"
        else -> userAgent
    }

    override fun isEnabled(): Boolean = true

    private fun tryProxySearch(query: String, limit: Int): List<Track> {
        if (!proxyAvailable()) return emptyList()
        val tracks = mutableListOf<Track>()
        val seen = mutableSetOf<String>()
        try {
            val q = java.net.URLEncoder.encode(query, "UTF-8")
            val request = Request.Builder()
                .url("$proxyBase/yt/search?q=$q&limit=$limit")
                .header("User-Agent", userAgent)
                .build()
            ytHttpClient.newCall(request).execute().use { response ->
                Log.d(TAG, "search proxy: HTTP ${response.code}")
                if (!response.isSuccessful) return emptyList()
                val text = response.body?.string().orEmpty()
                Log.d(TAG, "search proxy: body ${text.length}")
                val root = json.parseToJsonElement(text).jsonObject
                val items = root["tracks"]?.jsonArray
                if (items != null) for (item in items) {
                    val obj = item.jsonObject
                    val videoId = obj["id"]?.jsonPrimitive?.content ?: continue
                    if (videoId in seen) continue
                    seen.add(videoId)
                    val title = obj["title"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: "Unknown"
                    val artist = obj["artist"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: "Unknown"
                    val duration = (obj["duration_ms"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L)
                        .takeIf { it > 0L }
                        ?: parseDuration(obj["duration"]?.jsonPrimitive?.content)
                    tracks.add(Track(
                        id = "yt_$videoId",
                        title = title,
                        artist = artist,
                        album = "",
                        durationMs = duration,
                        coverUrl = obj["cover"]?.jsonPrimitive?.content ?: "",
                        streamUrl = obj["url"]?.jsonPrimitive?.content ?: "",
                        source = MusicSource.YOUTUBE_MUSIC,
                        quality = AudioQuality.HIGH
                    ))
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "search proxy: ERROR ${e.message}")
        }
        Log.d(TAG, "search proxy: parsed ${tracks.size}")
        return tracks.take(limit)
    }

    override suspend fun searchTracks(query: String, limit: Int): List<Track> =
        withContext(Dispatchers.IO) {
            var tracks = emptyList<Track>()

            outer@ for (ytHost in ytHosts) for (ytClient in ytClients) {
                val tag = "${ytClient.first}@${ytHost.substringAfter("://").substringBefore('/') }"
                try {
                    val body = json.encodeToString(
                        YtSearchRequest.serializer(),
                        YtSearchRequest(
                            context = YtContext(
                                YtClient(
                                    clientName = ytClient.first,
                                    clientVersion = ytClient.second
                                )
                            ),
                            query = query
                        )
                    )
                    val request = Request.Builder()
                        .url("$ytHost/search?key=$apiKey")
                        .post(body.toRequestBody("application/json; charset=utf-8".toMediaType()))
                        .header("User-Agent", clientUserAgent(ytClient.first))
                        .header("X-YouTube-Client-Name", ytClient.third)
                        .header("X-YouTube-Client-Version", ytClient.second)
                        .header("Origin", "https://www.youtube.com")
                        .header("Referer", "https://www.youtube.com/")
                        .header("Content-Type", "application/json")
                        .build()

                    ytHttpClient.newCall(request).execute().use { response ->
                        Log.d(TAG, "search $tag: HTTP ${response.code}")
                        if (!response.isSuccessful) return@use
                        val text = response.body?.string() ?: return@use
                        Log.d(TAG, "search $tag: body ${text.length}")
                        val parsed = parseYtSearch(text)
                        Log.d(TAG, "search $tag: parsed ${parsed.size}")
                        if (parsed.isNotEmpty()) {
                            tracks = parsed.take(limit)
                            return@use
                        }
                    }
                } catch (e: Exception) {
                    Log.d(TAG, "search $tag: ERROR ${e.message}")
                }
                if (tracks.isNotEmpty()) break@outer
            }

            if (tracks.isNotEmpty()) return@withContext tracks
            // Прокси — необязательный ускоритель: только если прямой путь пуст.
            tracks = tryProxySearch(query, limit)
            if (tracks.isNotEmpty()) return@withContext tracks
            val fb = fallbackItunesDeezer(query, limit)
            Log.d(TAG, "search fallback itunes/deezer: ${fb.size}")
            fb
        }

    override suspend fun getTrending(limit: Int): List<Track> =
        withContext(Dispatchers.IO) {
            val queries = listOf("top hits 2026", "самые популярные песни", "music hits")
            val tracks = mutableListOf<Track>()
            val seen = mutableSetOf<String>()
            for (q in queries) {
                try {
                    val found = searchTracks(q, limit)
                    Log.d(TAG, "trending[$q]: ${found.size}")
                    for (t in found) {
                        if (seen.add(t.id)) tracks.add(t)
                        if (tracks.size >= limit) break
                    }
                } catch (e: Exception) {
                    Log.d(TAG, "trending[$q]: ERROR ${e.message}")
                }
                if (tracks.size >= limit) break
            }
            Log.d(TAG, "trending total: ${tracks.size}")
            tracks.take(limit)
        }

    private val relayBase = ProxyEndpoints.RELAY_BASE

    private val relayProbeClient: OkHttpClient by lazy {
        ytHttpClient.newBuilder()
            .connectTimeout(1200, java.util.concurrent.TimeUnit.MILLISECONDS)
            .callTimeout(1500, java.util.concurrent.TimeUnit.MILLISECONDS)
            .build()
    }

    @Volatile
    private var relayCheckedAt = 0L

    // ВАЖНО: по умолчанию релея нет. Пока проверка не подтвердит ПК, отдаём
    // прямой googlevideo-URL. Иначе первый трек уходил на мёртвый
    // http://<PC>:8486/relay и ExoPlayer падал с "Source error".
    @Volatile
    private var relayAlive = false

    /** Cheap health check: the relay answers 400 to a request without url. */
    private fun relayAvailable(): Boolean {
        val now = System.currentTimeMillis()
        if (now - relayCheckedAt < 60_000L) return relayAlive
        relayCheckedAt = now
        relayAlive = try {
            relayProbeClient.newCall(
                Request.Builder().url(relayBase.removeSuffix("?url=")).build()
            ).execute().use { true }
        } catch (_: Exception) {
            false
        }
        Log.d(TAG, "relay available: $relayAlive")
        return relayAlive
    }

    @Volatile
    private var proxyProbeAt = 0L

    @Volatile
    private var proxyAlive = false

    /** The PC proxy is optional now: probe it fast once a minute, never block on it. */
    private fun proxyAvailable(): Boolean {
        val now = System.currentTimeMillis()
        if (now - proxyProbeAt < 60_000L) return proxyAlive
        proxyProbeAt = now
        proxyAlive = try {
            val probeClient = client.newBuilder()
                .connectTimeout(1500, java.util.concurrent.TimeUnit.MILLISECONDS)
                .callTimeout(1800, java.util.concurrent.TimeUnit.MILLISECONDS)
                .build()
            probeClient.newCall(Request.Builder().url("$proxyBase/").build())
                .execute().use { true }
        } catch (_: Exception) {
            false
        }
        Log.d(TAG, "proxy available: $proxyAlive")
        return proxyAlive
    }

    /**
     * googlevideo URLs are bound to the IP that generated them, and this phone's
     * carrier answers 403 on them. Route them through the PC relay when it is
     * reachable; otherwise keep the direct URL.
     */
    private fun relayed(url: String?): String? {
        if (url.isNullOrBlank()) return url
        if (!url.contains("googlevideo.com")) return url
        // Релей на ПК отвечал 400 на пробу и при этом отдавал битый поток на
        // реальный googlevideo-URL — ExoPlayer падал с "Source error". Прямая
        // googlevideo-ссылка на телефоне играет, поэтому релей не используем.
        if (url.startsWith(relayBase)) {
            return try {
                java.net.URLDecoder.decode(url.removePrefix(relayBase), "UTF-8")
            } catch (_: Exception) {
                url
            }
        }
        return url
    }

    override suspend fun resolveStream(track: Track): String? =
        withContext(Dispatchers.IO) { relayed(resolveStreamRaw(track)) }

    private suspend fun resolveStreamRaw(track: Track): String? =
        withContext(Dispatchers.IO) {
            val videoId = track.id.removePrefix("yt_")

            val proxyUrl = if (!proxyAvailable()) null else try {
                val request = Request.Builder()
                    .url("$proxyBase/yt/track/$videoId")
                    .header("User-Agent", userAgent)
                    .build()
                var found: String? = null
                proxyStreamClient.newCall(request).execute().use { response ->
                    Log.d(TAG, "stream proxy: HTTP ${response.code}")
                    if (response.isSuccessful) {
                        val root = json.parseToJsonElement(response.body?.string().orEmpty()).jsonObject
                        found = root["url"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                        Log.d(TAG, "stream proxy: url ${found ?: "none"}")
                    }
                }
                found
            } catch (e: Exception) {
                Log.d(TAG, "stream proxy: ERROR ${e.message}")
                null
            }

            if (!proxyUrl.isNullOrBlank()) return@withContext proxyUrl

            // ANDROID_VR — единственный клиент, который отдаёт прямые аудиоURL,
            // но антибот "моргает": один и тот же videoId то OK, то LOGIN_REQUIRED.
            // Поэтому несколько попыток с разными session-параметрами.
            val directUrl = playerWithRetry(videoId)
            if (!directUrl.isNullOrBlank()) return@withContext directUrl

            track.streamUrl.ifBlank { null }
                ?: itunesPreviewByTitle(track.title, track.artist)
        }

    /**
     * Каскад попыток player: без visitorData, со свежим visitorData, затем
     * с обновлённым visitorData из нового search. Между попытками — пауза.
     * Возвращает прямой audio URL или null.
     */
    private suspend fun playerWithRetry(videoId: String): String? {
        // 1) прогреть visitorData, если его ещё нет
        if (visitorData.isNullOrBlank()) {
            try {
                fetchVisitorData()
            } catch (_: Exception) {
            }
        }

        val attempts = listOf(
            null,          // текущий visitorData (или без него)
            visitorData,   // явный текущий
            "refresh"      // принудительно обновить visitorData и повторить
        )

        for ((index, mode) in attempts.withIndex()) {
            if (mode == "refresh") {
                try {
                    fetchVisitorData()
                } catch (_: Exception) {
                }
            }
            val url = tryPlayerUrl(videoId)
            if (!url.isNullOrBlank()) {
                Log.d(TAG, "player ok on attempt ${index + 1}")
                return url
            }
            kotlinx.coroutines.delay(700L)
        }
        Log.d(TAG, "player $videoId: all attempts failed")
        return null
    }

    /** Запрашивает свежий visitorData через дешёвый search-запрос. */
    private fun fetchVisitorData() {
        val body = json.encodeToString(
            YtSearchRequest.serializer(),
            YtSearchRequest(
                context = YtContext(client = YtClient()),
                query = "music"
            )
        )
        val request = Request.Builder()
            .url("$baseUrl/search?key=$apiKey")
            .post(body.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("User-Agent", clientUserAgent("ANDROID_VR"))
            .header("X-YouTube-Client-Name", "28")
            .header("X-YouTube-Client-Version", "1.60.50")
            .header("Origin", "https://www.youtube.com")
            .header("Referer", "https://www.youtube.com/")
            .header("Content-Type", "application/json")
            .build()
        ytHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return
            val text = response.body?.string() ?: return
            captureVisitor(json.parseToJsonElement(text).jsonObject)
        }
        Log.d(TAG, "visitorData refreshed: ${visitorData?.take(20) ?: "none"}")
    }

    /** Одна попытка player. Возвращает аудио URL только при status=OK. */
    private fun tryPlayerUrl(videoId: String): String? {
        return try {
            val client = YtClient(clientName = "ANDROID_VR", clientVersion = "1.60.50")
            val ctx = YtContext(client = client, visitorData = visitorData)
            val body = json.encodeToString(
                YtPlayerRequest.serializer(),
                YtPlayerRequest(context = ctx, videoId = videoId)
            )
            val builder = Request.Builder()
                .url("$baseUrl/player?key=$apiKey")
                .post(body.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("User-Agent", clientUserAgent("ANDROID_VR"))
                .header("X-YouTube-Client-Name", "28")
                .header("X-YouTube-Client-Version", "1.60.50")
                .header("Origin", "https://www.youtube.com")
                .header("Referer", "https://www.youtube.com/watch?v=$videoId")
                .header("Content-Type", "application/json")
            visitorData?.takeIf { it.isNotBlank() }?.let { builder.header("X-Goog-Visitor-Id", it) }

            ytPlayerClient.newCall(builder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.d(TAG, "player $videoId: HTTP ${response.code}")
                    return null
                }
                val text = response.body?.string() ?: return null
                val root = json.parseToJsonElement(text).jsonObject
                captureVisitor(root)
                val playability = root["playabilityStatus"]?.jsonObject
                    ?.get("status")?.jsonPrimitive?.content
                val reason = root["playabilityStatus"]?.jsonObject
                    ?.get("reason")?.jsonPrimitive?.content
                Log.d(TAG, "player $videoId: status=$playability body=${text.length}" +
                    if (playability == "OK") "" else " reason=${reason?.take(60)}")
                if (playability != "OK") return null

                val streamingData = root["streamingData"]?.jsonObject
                val adaptiveFormats = streamingData?.get("adaptiveFormats")?.jsonArray
                val audioFormat = adaptiveFormats?.firstOrNull { fmt ->
                    val itag = fmt.jsonObject["itag"]?.jsonPrimitive?.content
                    itag == "251" || itag == "140" || itag == "249" || itag == "139"
                } ?: adaptiveFormats?.lastOrNull { fmt ->
                    fmt.jsonObject["mimeType"]?.jsonPrimitive?.content
                        ?.startsWith("audio/") == true
                }

                audioFormat?.jsonObject?.get("url")?.jsonPrimitive?.content
                    ?: streamingData?.get("url")?.jsonPrimitive?.content
            }
        } catch (e: Exception) {
            Log.d(TAG, "player $videoId: ERROR ${e.message}")
            null
        }
    }

    private fun parseYtSearch(jsonText: String): List<Track> {
        return try {
            val root = json.parseToJsonElement(jsonText).jsonObject
            captureVisitor(root)
            val contents = root["contents"]?.jsonObject ?: return emptyList()

            val sectionList = contents["sectionListRenderer"]?.jsonObject
                ?: contents["twoColumnSearchResultsRenderer"]?.jsonObject
                    ?.get("primaryContents")?.jsonObject
                    ?.get("sectionListRenderer")?.jsonObject
                ?: contents["tabbedSearchResultsRenderer"]?.jsonObject
                    ?.get("tabs")?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("tabRenderer")?.jsonObject?.get("content")?.jsonObject
                    ?.get("sectionListRenderer")?.jsonObject
                ?: return emptyList()

            val items = sectionList["contents"]?.jsonArray ?: return emptyList()

            val tracks = mutableListOf<Track>()
            for (item in items) {
                val obj = item.jsonObject

                val isr = obj["itemSectionRenderer"]?.jsonObject
                if (isr != null) {
                    val isrContents = isr["contents"]?.jsonArray ?: continue
                    for (subItem in isrContents) {
                        val track = parseVideoRenderer(subItem.jsonObject)
                        if (track != null) tracks.add(track)
                    }
                }

                val msr = obj["musicShelfRenderer"]?.jsonObject
                if (msr != null) {
                    val msrContents = msr["contents"]?.jsonArray
                    if (msrContents != null) {
                        for (shelfItem in msrContents) {
                            val track = parseVideoRenderer(shelfItem.jsonObject)
                            if (track != null) tracks.add(track)
                        }
                    }
                }

                val mcs = obj["musicCardShelfRenderer"]?.jsonObject
                if (mcs != null) {
                    val mcsContents = mcs["contents"]?.jsonArray
                    if (mcsContents != null) {
                        for (cardItem in mcsContents) {
                            val track = parseVideoRenderer(cardItem.jsonObject)
                            if (track != null) tracks.add(track)
                        }
                    }
                }

                val shelf = obj["shelfRenderer"]?.jsonObject
                if (shelf != null) {
                    val shelfContents = shelf["content"]?.jsonObject
                        ?.get("expandedShelfContentsRenderer")?.jsonObject
                        ?.get("contents")?.jsonArray
                    if (shelfContents != null) {
                        for (shelfItem in shelfContents) {
                            val track = parseVideoRenderer(shelfItem.jsonObject)
                            if (track != null) tracks.add(track)
                        }
                    }
                }

                val lockup = obj["musicMultiSelectShelfRenderer"]?.jsonObject
                if (lockup != null) {
                    val lockupContents = lockup["contents"]?.jsonArray
                    if (lockupContents != null) {
                        for (item2 in lockupContents) {
                            val track = parseVideoRenderer(item2.jsonObject)
                            if (track != null) tracks.add(track)
                        }
                    }
                }
            }
            tracks
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseVideoRenderer(obj: JsonObject): Track? {
        return try {
            val vr = obj["videoRenderer"]?.jsonObject
                ?: obj["compactVideoRenderer"]?.jsonObject
                ?: obj["musicResponsiveListItemRenderer"]?.jsonObject
                ?: return null

            val videoId = vr["videoId"]?.jsonPrimitive?.content ?: return null

            val flexColumns = vr["flexColumns"]?.jsonArray

            fun flexText(index: Int): String? =
                flexColumns?.getOrNull(index)?.jsonObject
                    ?.get("musicResponsiveListItemFlexColumnRenderer")?.jsonObject
                    ?.get("text")?.jsonObject
                    ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("text")?.jsonPrimitive?.content

            val title = vr["title"]?.jsonObject
                ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("text")?.jsonPrimitive?.content
                ?: flexText(0)
                ?: "Unknown"

            val artist = vr["ownerText"]?.jsonObject
                ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("text")?.jsonPrimitive?.content
                ?: vr["longBylineText"]?.jsonObject
                    ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("text")?.jsonPrimitive?.content
                ?: vr["shortBylineText"]?.jsonObject
                    ?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("text")?.jsonPrimitive?.content
                    ?: flexText(1)
                    ?: "Unknown"

            val lengthText = vr["lengthText"]?.jsonObject
            val durationMs = parseDuration(
                lengthText?.get("simpleText")?.jsonPrimitive?.content
                    ?: lengthText?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                        ?.get("text")?.jsonPrimitive?.content
            ).takeIf { it > 0L }
                ?: parseDuration(flexText(2))

            val thumbnail = vr["thumbnail"]?.jsonObject
                ?.get("thumbnails")?.jsonArray
                ?.lastOrNull()?.jsonObject
                ?.get("url")?.jsonPrimitive?.content
                ?: ""

            Track(
                id = "yt_$videoId",
                title = title,
                artist = artist,
                album = "",
                durationMs = durationMs,
                coverUrl = thumbnail,
                streamUrl = "",
                source = MusicSource.YOUTUBE_MUSIC,
                quality = AudioQuality.MEDIUM
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun parseDuration(text: String?): Long {
        if (text.isNullOrBlank()) return 0L
        val parts = text.split(":").map { it.toLongOrNull() ?: 0L }
        return when (parts.size) {
            2 -> parts[0] * 60000 + parts[1] * 1000
            3 -> parts[0] * 3600000 + parts[1] * 60000 + parts[2] * 1000
            else -> 0L
        }
    }

    private fun parseYtBrowse(jsonText: String): List<Track> = parseYtSearch(jsonText)

    private fun itunesPreviewByTitle(title: String, artist: String): String? {
        return try {
            val q = java.net.URLEncoder.encode("$title $artist", "UTF-8")
            val request = Request.Builder()
                .url("https://itunes.apple.com/search?term=$q&entity=song&limit=5")
                .header("User-Agent", userAgent)
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val root = json.parseToJsonElement(response.body?.string().orEmpty()).jsonObject
                root["results"]?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("previewUrl")?.jsonPrimitive?.content
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fallbackItunesDeezer(query: String, limit: Int): List<Track> {
        val tracks = mutableListOf<Track>()
        val seen = mutableSetOf<String>()

        try {
            val q = java.net.URLEncoder.encode(query, "UTF-8")
            val request = Request.Builder()
                .url("https://itunes.apple.com/search?term=$q&entity=song&limit=${minOf(limit, 25)}")
                .header("User-Agent", userAgent)
                .build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val root = json.parseToJsonElement(response.body?.string().orEmpty()).jsonObject
                    val items = root["results"]?.jsonArray
                    if (items != null) for (item in items) {
                        val obj = item.jsonObject
                        val id = obj["trackId"]?.jsonPrimitive?.content ?: continue
                        if (id in seen) continue
                        seen.add(id)
                        tracks.add(Track(
                            id = "yt_itunes_$id",
                            title = obj["trackName"]?.jsonPrimitive?.content ?: "Unknown",
                            artist = obj["artistName"]?.jsonPrimitive?.content ?: "Unknown",
                            album = obj["collectionName"]?.jsonPrimitive?.content ?: "",
                            durationMs = obj["trackTimeMillis"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L,
                            coverUrl = (obj["artworkUrl100"]?.jsonPrimitive?.content ?: "")
                                .replace("100x100", "500x500"),
                            streamUrl = obj["previewUrl"]?.jsonPrimitive?.content ?: "",
                            source = MusicSource.YOUTUBE_MUSIC,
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
                val request = Request.Builder()
                    .url("https://api.deezer.com/search?q=$q&limit=${minOf(limit, 25)}")
                    .header("User-Agent", userAgent)
                    .build()
                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val root = json.parseToJsonElement(response.body?.string().orEmpty()).jsonObject
                        val items = root["data"]?.jsonArray
                        if (items != null) for (item in items) {
                            val obj = item.jsonObject
                            val id = obj["id"]?.jsonPrimitive?.content ?: continue
                            if (id in seen) continue
                            seen.add(id)
                            val album = obj["album"]?.jsonObject
                            tracks.add(Track(
                                id = "yt_dz_$id",
                                title = obj["title"]?.jsonPrimitive?.content ?: "Unknown",
                                artist = obj["artist"]?.jsonObject?.get("name")?.jsonPrimitive?.content ?: "Unknown",
                                album = album?.get("title")?.jsonPrimitive?.content ?: "",
                                durationMs = (obj["duration"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0) * 1000L,
                                coverUrl = album?.get("cover_xl")?.jsonPrimitive?.content
                                    ?: album?.get("cover_big")?.jsonPrimitive?.content ?: "",
                                streamUrl = obj["preview"]?.jsonPrimitive?.content ?: "",
                                source = MusicSource.YOUTUBE_MUSIC,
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

    @Serializable
    data class YtSearchRequest(
        val context: YtContext = YtContext(),
        val query: String
    )

    @Serializable
    data class YtBrowseRequest(
        val context: YtContext = YtContext(),
        val params: String
    )

    @Serializable
    data class YtPlayerRequest(
        val context: YtContext = YtContext(),
        val videoId: String,
        val contentCheckOk: Boolean = true,
        val racyCheckOk: Boolean = true
    )

    @Serializable
    data class YtContext(
        val client: YtClient = YtClient(),
        val visitorData: String? = null
    )

    @Serializable
    data class YtClient(
        val clientName: String = "ANDROID_VR",
        val clientVersion: String = "1.60.50",
        val hl: String = "ru",
        val gl: String = "RU",
        val androidSdkVersion: Int = 32,
        val osName: String = "Android",
        val osVersion: String = "12"
    )
}
