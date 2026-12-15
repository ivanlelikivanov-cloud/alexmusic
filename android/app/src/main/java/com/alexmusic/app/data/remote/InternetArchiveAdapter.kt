package com.alexmusic.app.data.remote

import com.alexmusic.app.domain.model.AudioQuality
import com.alexmusic.app.domain.model.MusicSource
import com.alexmusic.app.domain.model.Track
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Query
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/**
 * Internet Archive adapter.
 * Docs: https://archive.org/developers/
 *
 * Massive open collection of audio recordings.
 * Search via advancedsearch API. Streams are direct file URLs.
 * Trending uses mediatype:audio sorted by downloads (most popular audio).
 */
@Singleton
class InternetArchiveAdapter @Inject constructor(
    @Named("archive") private val retrofit: Retrofit
) : PlatformAdapter {

    override val source = MusicSource.INTERNET_ARCHIVE

    private val api: ArchiveApi = retrofit.create(ArchiveApi::class.java)

    override fun isEnabled(): Boolean = true

    override suspend fun searchTracks(query: String, limit: Int): List<Track> {
        return try {
            val response = api.search(
                q = "title:($query) OR description:($query) OR creator:($query)",
                fl = listOf("identifier", "title", "creator", "mediatype", "collection"),
                rows = limit,
                output = "json"
            )
            response.response?.docs?.mapNotNull { item ->
                val obj = item.jsonObject ?: return@mapNotNull null
                val identifier = obj["identifier"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val title = obj["title"]?.jsonPrimitive?.content ?: identifier
                val creator = obj["creator"]?.jsonPrimitive?.content ?: "Unknown"
                val collection = obj["collection"]?.jsonPrimitive?.content ?: ""
                val isAudio = (obj["mediatype"]?.jsonPrimitive?.content == "audio") ||
                    collection.contains("audio", ignoreCase = true)
                if (!isAudio) return@mapNotNull null

                val streamUrl = "https://archive.org/download/$identifier/$identifier.mp3"
                val coverUrl = "https://archive.org/services/img/$identifier"

                Track(
                    id = "archive_$identifier",
                    title = title,
                    artist = creator,
                    album = "",
                    durationMs = 0L,
                    coverUrl = coverUrl,
                    streamUrl = streamUrl,
                    source = MusicSource.INTERNET_ARCHIVE,
                    quality = AudioQuality.MEDIUM
                )
            } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    override suspend fun getTrending(limit: Int): List<Track> {
        return try {
            // Most downloaded audio items (broad query, sorted by popularity)
            val response = api.search(
                q = "mediatype:audio AND format:MP3",
                fl = listOf("identifier", "title", "creator", "mediatype", "collection"),
                rows = limit,
                output = "json",
                sort = "downloads desc"
            )
            val tracks = response.response?.docs?.mapNotNull { item ->
                val obj = item.jsonObject ?: return@mapNotNull null
                val identifier = obj["identifier"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val title = obj["title"]?.jsonPrimitive?.content ?: identifier
                val creator = obj["creator"]?.jsonPrimitive?.content ?: "Unknown"
                val streamUrl = "https://archive.org/download/$identifier/$identifier.mp3"
                val coverUrl = "https://archive.org/services/img/$identifier"

                Track(
                    id = "archive_$identifier",
                    title = title,
                    artist = creator,
                    album = "",
                    durationMs = 0L,
                    coverUrl = coverUrl,
                    streamUrl = streamUrl,
                    source = MusicSource.INTERNET_ARCHIVE,
                    quality = AudioQuality.MEDIUM
                )
            } ?: emptyList()

            if (tracks.isNotEmpty()) tracks
            else {
                // Fallback: live music collection (eTree, etc.)
                val fallback = api.search(
                    q = "mediatype:audio AND collection:etree",
                    fl = listOf("identifier", "title", "creator", "mediatype", "collection"),
                    rows = limit,
                    output = "json",
                    sort = "downloads desc"
                )
                fallback.response?.docs?.mapNotNull { item ->
                    val obj = item.jsonObject ?: return@mapNotNull null
                    val identifier = obj["identifier"]?.jsonPrimitive?.content ?: return@mapNotNull null
                    val title = obj["title"]?.jsonPrimitive?.content ?: identifier
                    val creator = obj["creator"]?.jsonPrimitive?.content ?: "Unknown"
                    val streamUrl = "https://archive.org/download/$identifier/$identifier.mp3"
                    val coverUrl = "https://archive.org/services/img/$identifier"

                    Track(
                        id = "archive_$identifier",
                        title = title,
                        artist = creator,
                        album = "",
                        durationMs = 0L,
                        coverUrl = coverUrl,
                        streamUrl = streamUrl,
                        source = MusicSource.INTERNET_ARCHIVE,
                        quality = AudioQuality.MEDIUM
                    )
                } ?: emptyList()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    override suspend fun resolveStream(track: Track): String? {
        return if (track.streamUrl.isNotBlank()) track.streamUrl else null
    }

    // --- Retrofit API ---

    interface ArchiveApi {
        @GET("advancedsearch.php")
        suspend fun search(
            @Query("q") q: String,
            @Query("fl[]") fl: List<String>,
            @Query("rows") rows: Int,
            @Query("output") output: String,
            @Query("sort") sort: String = "relevance"
        ): ArchiveSearchResponse
    }

    // --- DTOs ---

    @Serializable
    data class ArchiveSearchResponse(
        val response: ArchiveResponse? = null
    )

    @Serializable
    data class ArchiveResponse(
        val numFound: Int = 0,
        val docs: List<JsonElement>? = null
    )
}
