package com.alexmusic.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.alexmusic.app.data.local.dao.FavoriteTrackDao
import com.alexmusic.app.data.local.dao.HistoryDao
import com.alexmusic.app.data.local.dao.PlaylistDao
import com.alexmusic.app.data.local.dao.PlaylistTrackDao
import com.alexmusic.app.data.local.entity.FavoriteTrackEntity
import com.alexmusic.app.data.local.entity.HistoryEntity
import com.alexmusic.app.data.local.entity.PlaylistEntity
import com.alexmusic.app.data.local.entity.PlaylistTrackEntity

@Database(
    entities = [
        FavoriteTrackEntity::class,
        HistoryEntity::class,
        PlaylistEntity::class,
        PlaylistTrackEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AlexMusicDatabase : RoomDatabase() {

    abstract fun favoriteTrackDao(): FavoriteTrackDao
    abstract fun historyDao(): HistoryDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun playlistTrackDao(): PlaylistTrackDao
}
