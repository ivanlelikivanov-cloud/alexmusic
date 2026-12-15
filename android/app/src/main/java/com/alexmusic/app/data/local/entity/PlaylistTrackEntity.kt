package com.alexmusic.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "playlist_tracks",
    indices = [Index(value = ["playlistId", "position"])]
)
data class PlaylistTrackEntity(
    @PrimaryKey val id: String,
    val playlistId: String,
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String,
    val coverUrl: String,
    val streamUrl: String,
    val source: String,
    val durationMs: Long,
    val position: Int,
    val addedAt: Long = System.currentTimeMillis()
)
