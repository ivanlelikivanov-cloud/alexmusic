package com.alexmusic.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class RadioStation(
    val id: String,
    val name: String,
    val url: String,
    val urlResolved: String = "",
    val homepage: String = "",
    val tags: List<String> = emptyList(),
    val genre: String = "",
    val country: String = "",
    val countryCode: String = "",
    val state: String = "",
    val votes: Int = 0,
    val votePercent: Double = 0.0,
    val bitrate: Int = 0,
    val favicon: String = "",
    val isLive: Boolean = true
)
