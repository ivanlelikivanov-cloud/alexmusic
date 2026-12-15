package com.alexmusic.app.player

import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.ControllerInfo
import androidx.media3.session.MediaSessionService
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Media3 MediaSessionService for background playback.
 * Started automatically by MediaSession when playback begins.
 * Provides lock-screen controls, notification, and Bluetooth A2DP.
 */
@AndroidEntryPoint
class AlexMusicMediaService : MediaSessionService() {

    @Inject
    lateinit var playerManager: PlayerManager

    override fun onGetSession(controllerInfo: ControllerInfo): MediaSession? {
        playerManager.initialize()
        return playerManager.getMediaSession()
    }
}
