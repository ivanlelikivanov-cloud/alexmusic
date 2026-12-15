package com.alexmusic.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for the Track domain model and its helper logic.
 */
class TrackTest {

    @Test
    fun `track defaults are sensible`() {
        val track = Track(
            id = "test_1",
            title = "Song",
            artist = "Artist",
            source = MusicSource.JAMENDO
        )
        assertEquals(0L, track.durationMs)
        assertEquals("", track.album)
        assertEquals("", track.streamUrl)
        assertEquals(AudioQuality.UNKNOWN, track.quality)
        assertEquals(false, track.explicit)
        assertEquals(false, track.isRadio)
    }

    @Test
    fun `music source labels are non-empty`() {
        MusicSource.entries.forEach { source ->
            assertTrue("Label for ${source.name} should not be blank", source.label.isNotBlank())
        }
    }

    @Test
    fun `audio quality bitrate ordering`() {
        assertTrue(AudioQuality.LOSSLESS.bitrateKbps == 0) // 0 = lossless (no fixed bitrate)
        assertTrue(AudioQuality.HIGH.bitrateKbps > AudioQuality.MEDIUM.bitrateKbps)
        assertTrue(AudioQuality.MEDIUM.bitrateKbps > AudioQuality.LOW.bitrateKbps)
    }
}
