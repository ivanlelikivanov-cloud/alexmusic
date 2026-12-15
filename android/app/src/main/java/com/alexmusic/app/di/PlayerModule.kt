package com.alexmusic.app.di

import android.content.Context
import com.alexmusic.app.domain.repository.TrackRepository
import com.alexmusic.app.drm.DrmCompatibilityEngine
import com.alexmusic.app.network.SmartRouter
import com.alexmusic.app.player.PlayerManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object PlayerModule {

    @Provides
    @Singleton
    fun providePlayerManager(
        @ApplicationContext context: Context,
        drmEngine: DrmCompatibilityEngine,
        smartRouter: SmartRouter,
        trackRepository: TrackRepository
    ): PlayerManager = PlayerManager(context, drmEngine, smartRouter, trackRepository)
}
