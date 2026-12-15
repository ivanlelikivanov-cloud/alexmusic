package com.alexmusic.app.di

import android.content.Context
import androidx.room.Room
import com.alexmusic.app.data.local.AlexMusicDatabase
import com.alexmusic.app.data.local.dao.FavoriteTrackDao
import com.alexmusic.app.data.local.dao.HistoryDao
import com.alexmusic.app.data.local.dao.PlaylistDao
import com.alexmusic.app.data.local.dao.PlaylistTrackDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AlexMusicDatabase =
        Room.databaseBuilder(
            context,
            AlexMusicDatabase::class.java,
            "alex_music_db"
        )
            .fallbackToDestructiveMigration()
            .build()

    @Provides
    fun provideFavoriteDao(db: AlexMusicDatabase): FavoriteTrackDao = db.favoriteTrackDao()

    @Provides
    fun provideHistoryDao(db: AlexMusicDatabase): HistoryDao = db.historyDao()

    @Provides
    fun providePlaylistDao(db: AlexMusicDatabase): PlaylistDao = db.playlistDao()

    @Provides
    fun providePlaylistTrackDao(db: AlexMusicDatabase): PlaylistTrackDao = db.playlistTrackDao()
}
