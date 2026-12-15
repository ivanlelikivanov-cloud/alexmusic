package com.alexmusic.app.player

import android.content.Intent
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.ControllerInfo
import androidx.media3.session.MediaSessionService
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Media3 MediaSessionService for background playback.
 * Держит foreground-уведомление с кнопками play/pause/next/prev
 * (шторка и локскрин), не даёт системе убить воспроизведение.
 */
@AndroidEntryPoint
class AlexMusicMediaService : MediaSessionService() {

    @Inject
    lateinit var playerManager: PlayerManager

    override fun onCreate() {
        super.onCreate()
        ensureSession()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureSession()
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onGetSession(controllerInfo: ControllerInfo): MediaSession? {
        ensureSession()
        return playerManager.getMediaSession()
    }

    /**
     * PlayerManager владеет единственной MediaSession. Сервису нужно явно
     * добавить её через addSession, иначе Media3 не строит уведомление и не
     * переводит сервис в foreground.
     */
    private fun ensureSession() {
        playerManager.initialize()
        val session = playerManager.getMediaSession() ?: return
        if (!isSessionAdded(session)) {
            addSession(session)
        }
    }
}
