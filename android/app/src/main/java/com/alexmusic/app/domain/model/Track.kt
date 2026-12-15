package com.alexmusic.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val coverUrl: String = "",
    val streamUrl: String = "",
    val source: MusicSource,
    val quality: AudioQuality = AudioQuality.UNKNOWN,
    val explicit: Boolean = false,
    val isRadio: Boolean = false,
    val metadata: Map<String, String> = emptyMap()
)

enum class MusicSource(val label: String) {
    VK("VK Музыка"),
    YANDEX("Яндекс Музыка"),
    YOUTUBE_MUSIC("YouTube Music"),
    SPOTIFY("Spotify"),
    JAMENDO("Jamendo"),
    SOUNDCLOUD("SoundCloud"),
    AUDIUS("Audius"),
    RADIO_BROWSER("Radio Browser"),
    SOMAFM("SomaFM"),
    INTERNET_ARCHIVE("Internet Archive"),
    DEEZER("Deezer"),
    LOCAL("Local"),
    UNKNOWN("Unknown")
}

enum class AudioQuality(val label: String, val bitrateKbps: Int) {
    LOSSLESS("Lossless", 0),
    HIGH("High", 320),
    MEDIUM("Medium", 192),
    LOW("Low", 128),
    STREAM("Stream", 0),
    UNKNOWN("Unknown", 0)
}
