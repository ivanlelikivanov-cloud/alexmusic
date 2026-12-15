package com.alexmusic.app.di

import com.alexmusic.app.data.remote.AudiusAdapter
import com.alexmusic.app.data.remote.DeezerAdapter
import com.alexmusic.app.data.remote.InternetArchiveAdapter
import com.alexmusic.app.data.remote.JamendoAdapter
import com.alexmusic.app.data.remote.PlatformAdapter
import com.alexmusic.app.data.remote.RadioAdapter
import com.alexmusic.app.data.remote.RadioBrowserAdapter
import com.alexmusic.app.data.remote.SomaFMAdapter
import com.alexmusic.app.data.remote.SoundCloudAdapter
import com.alexmusic.app.data.remote.SpotifyAdapter
import com.alexmusic.app.data.remote.VKMusicAdapter
import com.alexmusic.app.data.remote.YandexMusicAdapter
import com.alexmusic.app.data.remote.YouTubeMusicAdapter
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Wrapper to avoid Dagger List<T> vs List<? extends T> key mismatch.
 */
data class PlatformAdapters(val list: List<PlatformAdapter>)
data class RadioAdapters(val list: List<RadioAdapter>)

@Module
@InstallIn(SingletonComponent::class)
object AdapterModule {

    @Provides
    @Singleton
    fun providePlatformAdapters(
        vk: VKMusicAdapter,
        yandex: YandexMusicAdapter,
        youTube: YouTubeMusicAdapter,
        spotify: SpotifyAdapter,
        jamendo: JamendoAdapter,
        soundCloud: SoundCloudAdapter,
        audius: AudiusAdapter,
        deezer: DeezerAdapter,
        internetArchive: InternetArchiveAdapter
    ): PlatformAdapters = PlatformAdapters(
        listOf(vk, yandex, youTube, spotify, jamendo, soundCloud, audius, deezer, internetArchive)
    )

    @Provides
    @Singleton
    fun provideRadioAdapters(
        radioBrowser: RadioBrowserAdapter,
        somaFM: SomaFMAdapter
    ): RadioAdapters = RadioAdapters(
        listOf(radioBrowser, somaFM)
    )
}
