package com.alexmusic.app.di

import com.alexmusic.app.data.repository.RadioRepositoryImpl
import com.alexmusic.app.data.repository.TrackRepositoryImpl
import com.alexmusic.app.domain.repository.RadioRepository
import com.alexmusic.app.domain.repository.TrackRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object RepositoryModule {

    @Provides
    @Singleton
    fun provideTrackRepository(
        adapters: PlatformAdapters,
        smartRouter: com.alexmusic.app.network.SmartRouter
    ): TrackRepository = TrackRepositoryImpl(adapters.list, smartRouter)

    @Provides
    @Singleton
    fun provideRadioRepository(
        adapters: RadioAdapters,
        smartRouter: com.alexmusic.app.network.SmartRouter
    ): RadioRepository = RadioRepositoryImpl(adapters.list, smartRouter)
}
