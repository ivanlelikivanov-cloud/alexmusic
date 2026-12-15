package com.alexmusic.app.data.repository

import com.alexmusic.app.data.remote.PlatformAdapter
import com.alexmusic.app.domain.model.AudioQuality
import com.alexmusic.app.domain.model.MusicSource
import com.alexmusic.app.domain.model.Track
import com.alexmusic.app.domain.repository.StreamStatus
import com.alexmusic.app.network.SmartRouter
import com.alexmusic.app.network.NetworkConfig
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for TrackRepositoryImpl — deduplication, sorting, and multi-search orchestration.
 */
class TrackRepositoryImplTest {

    private val mockRouter = SmartRouter(NetworkConfig())

    private fun makeAdapter(source: MusicSource, tracks: List<Track>) = object : PlatformAdapter {
        override val source = source
        override fun isEnabled(): Boolean = true
        override suspend fun searchTracks(query: String, limit: Int): List<Track> = tracks.take(limit)
        override suspend fun getTrending(limit: Int): List<Track> = tracks.take(limit)
        override suspend fun resolveStream(track: Track): String? = track.streamUrl.ifBlank { null }
    }

    private fun makeTrack(id: String, title: String, artist: String, source: MusicSource) = Track(
        id = id,
        title = title,
        artist = artist,
        source = source,
        durationMs = 180_000,
        quality = AudioQuality.HIGH
    )

    @Test
    fun `multiSearch deduplicates by title and artist`() = runTest {
        val adapterA = makeAdapter(MusicSource.JAMENDO, listOf(
            makeTrack("a1", "Bohemian Rhapsody", "Queen", MusicSource.JAMENDO)
        ))
        val adapterB = makeAdapter(MusicSource.SOUNDCLOUD, listOf(
            makeTrack("b1", "Bohemian Rhapsody", "Queen", MusicSource.SOUNDCLOUD)
        ))
        val repo = TrackRepositoryImpl(listOf(adapterA, adapterB), mockRouter)

        val results = repo.multiSearch("Bohemian Rhapsody", limit = 50)

        // Both adapters return the same (title, artist) pair → should be deduplicated to 1
        assertEquals(1, results.size)
        assertEquals("Bohemian Rhapsody", results[0].title)
    }

    @Test
    fun `multiSearch returns empty for blank query`() = runTest {
        val adapter = makeAdapter(MusicSource.JAMENDO, listOf(
            makeTrack("a1", "Song", "Artist", MusicSource.JAMENDO)
        ))
        val repo = TrackRepositoryImpl(listOf(adapter), mockRouter)

        val results = repo.multiSearch("   ", limit = 50)
        assertTrue(results.isEmpty())
    }

    @Test
    fun `multiSearch respects limit`() = runTest {
        val tracks = (1..20).map { i ->
            makeTrack("t$i", "Song $i", "Artist $i", MusicSource.JAMENDO)
        }
        val adapter = makeAdapter(MusicSource.JAMENDO, tracks)
        val repo = TrackRepositoryImpl(listOf(adapter), mockRouter)

        val results = repo.multiSearch("Song", limit = 5)
        assertTrue(results.size <= 5)
    }

    @Test
    fun `disabled adapters are skipped`() = runTest {
        val enabledAdapter = makeAdapter(MusicSource.JAMENDO, listOf(
            makeTrack("a1", "Song", "Artist", MusicSource.JAMENDO)
        ))
        val disabledAdapter = object : PlatformAdapter {
            override val source = MusicSource.SOUNDCLOUD
            override fun isEnabled(): Boolean = false
            override suspend fun searchTracks(query: String, limit: Int): List<Track> =
                listOf(makeTrack("b1", "Should Not Appear", "X", MusicSource.SOUNDCLOUD))
            override suspend fun getTrending(limit: Int): List<Track> = emptyList()
            override suspend fun resolveStream(track: Track): String? = null
        }
        val repo = TrackRepositoryImpl(listOf(enabledAdapter, disabledAdapter), mockRouter)

        val results = repo.multiSearch("Song", limit = 50)
        assertTrue(results.none { it.title == "Should Not Appear" })
    }

    @Test
    fun `verifyStream returns UNAVAILABLE for blank URL`() = runTest {
        val adapter = makeAdapter(MusicSource.JAMENDO, emptyList())
        val repo = TrackRepositoryImpl(listOf(adapter), mockRouter)
        val track = makeTrack("t1", "Song", "Artist", MusicSource.JAMENDO).copy(streamUrl = "")

        val status = repo.verifyStream(track)
        assertEquals(StreamStatus.UNAVAILABLE, status)
    }
}
