package com.alexmusic.app.player

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.Log
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import com.alexmusic.app.MainActivity
import com.alexmusic.app.domain.model.Track
import com.alexmusic.app.drm.DrmCompatibilityEngine
import com.alexmusic.app.domain.repository.TrackRepository
import com.alexmusic.app.network.SmartRouter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

/**
 * Central player manager.
 * Wraps ExoPlayer + MediaSession for background playback,
 * handles DRM, queue management, and stream recovery.
 */
@Singleton
class PlayerManager(
    @ApplicationContext private val context: Context,
    private val drmEngine: DrmCompatibilityEngine,
    private val smartRouter: SmartRouter,
    private val trackRepository: TrackRepository
) : Player.Listener {

    companion object {
        private const val TAG = "PlayerManager"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val resolvingIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val enrichSemaphore = Semaphore(3)

    @Volatile
    private var queueGeneration = 0
    private val recoveredIds = mutableSetOf<String>()

    private var exoPlayer: ExoPlayer? = null
    private var mediaSession: MediaSession? = null

    // --- State ---

    data class PlayerState(
        val isPlaying: Boolean = false,
        val currentTrack: Track? = null,
        val queue: List<Track> = emptyList(),
        val positionMs: Long = 0L,
        val durationMs: Long = 0L,
        val isBuffering: Boolean = false,
        val playbackSpeed: Float = 1.0f,
        val isShuffle: Boolean = false,
        val repeatMode: RepeatMode = RepeatMode.OFF,
        val error: String? = null
    )

    enum class RepeatMode { OFF, ALL, ONE }

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    // --- Initialization ---

    fun initialize() {
        if (exoPlayer != null) return

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val okHttpFactory = OkHttpDataSource.Factory(
            OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .callTimeout(120, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .followRedirects(true)
                .build()
        )

        val mediaSourceFactory = DefaultMediaSourceFactory(okHttpFactory)

        // Буфер побольше: на сетевом стриме дефолт давал частые «дозагрузки»
        // и паузы между треками. Держим 30с минимум и старт за 1.5с.
        val loadControl = androidx.media3.exoplayer.DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                30_000,
                120_000,
                1_500,
                3_000
            )
            .build()

        val player = ExoPlayer.Builder(context)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()

        player.addListener(this)
        exoPlayer = player

        val sessionActivity = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        mediaSession = MediaSession.Builder(context, player)
            .setSessionActivity(sessionActivity)
            .build()

        // Поднимаем MediaSessionService: он держит foreground-уведомление
        // (шторка/локскрин) с кнопками play/pause/next/prev. Без старта
        // сервиса MediaSession сама уведомление не показывает.
        runCatching {
            context.startService(Intent(context, AlexMusicMediaService::class.java))
        }
    }

    fun release() {
        mediaSession?.release()
        mediaSession = null
        exoPlayer?.release()
        exoPlayer = null
    }

    // --- Playback Control ---

    suspend fun play(track: Track, queue: List<Track> = emptyList()) {
        initialize()
        val player = exoPlayer ?: return

        val queueItems = if (queue.isEmpty()) listOf(track) else queue
        recoveredIds.clear()

        // Playback must not wait for the whole queue: resolve the requested track
        // first, start it, and resolve the rest in the background.
        val currentIndex = queueItems.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        val requested = queueItems[currentIndex]

        // Show the track (with a spinner) while its stream is being resolved
        // instead of leaving the mini player empty for half a minute.
        _state.value = _state.value.copy(
            currentTrack = requested,
            queue = queueItems,
            isBuffering = true,
            error = null
        )

        // Мгновенный старт: если у трека уже есть готовый http-URL (превью из
        // поиска, закэшированный googlevideo и т.п.) — играем сразу, а полный
        // поток догружаем в фоне и подменяем на ходу. Без этого тап висел до
        // 10 с, пока resolveStream обойдёт все площадки.
        val readyUrl = requested.streamUrl.trim().takeIf { it.startsWith("http") }
        if (readyUrl != null) {
            withContext(Dispatchers.Main) {
                player.setMediaItems(queueItems.map { it.toMediaItem() }, currentIndex, 0L)
                player.prepare()
                player.play()
            }
            queueGeneration++
            val generation = queueGeneration
            upgradeCurrentInBackground(requested, currentIndex, generation)
            resolveRestInBackground(queueItems, currentIndex, generation)
            return
        }

        val currentResolved = resolveTrack(requested)
        if (currentResolved == null) {
            _state.value = _state.value.copy(
                currentTrack = track,
                queue = queueItems,
                isPlaying = false,
                isBuffering = false,
                error = "Не удалось найти полный поток для «${track.title}»"
            )
            return
        }

        val items = queueItems.toMutableList().also { it[currentIndex] = currentResolved }

        _state.value = _state.value.copy(
            currentTrack = currentResolved,
            queue = items,
            isBuffering = true,
            error = null
        )

        withContext(Dispatchers.Main) {
            player.setMediaItems(items.map { it.toMediaItem() }, currentIndex, 0L)
            player.prepare()
            player.play()
        }

        queueGeneration++
        resolveRestInBackground(items, currentIndex, queueGeneration)
    }

    /**
     * Мы уже играем то, что было у трека (например, 30-секундный превью из поиска).
     * В фоне достаём полный поток и подменяем элемент на ходу, не останавливая звук.
     */
    private fun upgradeCurrentInBackground(track: Track, index: Int, generation: Int) {
        if (trackRepository.isPlayableStream(track) && !trackRepository.isPreviewStream(track)) {
            return
        }
        if (!resolvingIds.add(track.id)) return
        scope.launch {
            try {
                val resolved = resolveTrack(track) ?: return@launch
                if (resolved.streamUrl == track.streamUrl) return@launch
                if (generation != queueGeneration) return@launch
                val player = exoPlayer ?: return@launch
                withContext(Dispatchers.Main) {
                    if (generation != queueGeneration) return@withContext
                    val stillCurrent = player.currentMediaItemIndex == index &&
                        player.currentMediaItem?.mediaId == track.id
                    if (!stillCurrent) return@withContext
                    val position = player.currentPosition
                    // isPlaying ложно во время буферизации/старта, из-за этого
                    // подмена элемента на ходу «тихо» ставила трек на паузу.
                    // playWhenReady отражает намерение пользователя.
                    val shouldPlay = player.playWhenReady
                    player.replaceMediaItem(index, resolved.toMediaItem())
                    player.seekTo(index, position)
                    player.playWhenReady = shouldPlay
                    val queue = _state.value.queue.toMutableList()
                    if (index in queue.indices) {
                        queue[index] = resolved
                        _state.value = _state.value.copy(currentTrack = resolved, queue = queue)
                    }
                }
            } catch (_: Exception) {
            } finally {
                resolvingIds.remove(track.id)
            }
        }
    }

    private fun resolveRestInBackground(items: List<Track>, skipIndex: Int, generation: Int) {
        if (items.size <= 1) return
        // Резолвим не всю очередь (60 треков давали нагрузку и лаги), а только
        // ближнее окно: следующие 8 треков по порядку. Дальние дорезолвятся,
        // когда до них дойдёт очередь.
        val window = (skipIndex + 1..skipIndex + 8).filter { it in items.indices }
        scope.launch {
            coroutineScope {
                window.forEach { index ->
                    val item = items[index]
                    if (trackRepository.isPlayableStream(item)) return@forEach
                    launch {
                        if (generation != queueGeneration) return@launch
                        val resolved = try {
                            enrichSemaphore.withPermit { resolveTrack(item) }
                        } catch (_: Exception) {
                            null
                        } ?: return@launch
                        if (generation != queueGeneration) return@launch
                        val player = exoPlayer ?: return@launch
                        withContext(Dispatchers.Main) {
                            if (generation != queueGeneration) return@withContext
                            val count = player.mediaItemCount
                            if (index < count) {
                                player.replaceMediaItem(index, resolved.toMediaItem())
                            }
                            val queue = _state.value.queue.toMutableList()
                            if (index in queue.indices) {
                                queue[index] = resolved
                                _state.value = _state.value.copy(queue = queue)
                            }
                        }
                    }
                }
            }
        }
    }

    private suspend fun resolveTrack(track: Track): Track? {
        // Deezer/Spotify/iTunes hold a 30 s preview URL; re-resolve it
        // to a full-length stream instead of playing the clip.
        // googlevideo and relay URLs expire, so they always get a fresh resolve.
        val expiring = track.streamUrl.contains("googlevideo.com") ||
            track.streamUrl.contains("/relay?url=")
        val url = if (trackRepository.isPlayableStream(track) && !expiring) {
            track.streamUrl
        } else {
            withTimeoutOrNull(35_000) { trackRepository.resolveStream(track) }
        }
        return if (url.isNullOrBlank()) null else track.copy(streamUrl = url)
    }

    fun playNext() {
        exoPlayer?.seekToNext()
    }

    fun playPrevious() {
        val player = exoPlayer ?: return
        if (player.currentPosition > 3000) {
            player.seekTo(0)
        } else {
            player.seekToPrevious()
        }
    }

    fun togglePlayPause() {
        val player = exoPlayer ?: return
        // isPlaying = false и во время буферизации: тогда тап по «Паузе»
        // вместо паузы запускал play() заново. playWhenReady — намерение.
        if (player.playWhenReady) player.pause() else player.play()
    }

    fun seekTo(positionMs: Long) {
        exoPlayer?.seekTo(positionMs)
    }

    fun setPlaybackSpeed(speed: Float) {
        exoPlayer?.setPlaybackSpeed(speed)
        _state.value = _state.value.copy(playbackSpeed = speed)
    }

    fun setShuffle(enabled: Boolean) {
        exoPlayer?.shuffleModeEnabled = enabled
        _state.value = _state.value.copy(isShuffle = enabled)
    }

    fun setRepeatMode(mode: RepeatMode) {
        when (mode) {
            RepeatMode.OFF -> exoPlayer?.repeatMode = Player.REPEAT_MODE_OFF
            RepeatMode.ALL -> exoPlayer?.repeatMode = Player.REPEAT_MODE_ALL
            RepeatMode.ONE -> exoPlayer?.repeatMode = Player.REPEAT_MODE_ONE
        }
        _state.value = _state.value.copy(repeatMode = mode)
    }

    fun addToQueue(track: Track) {
        val queue = _state.value.queue.toMutableList().also { it.add(track) }
        _state.value = _state.value.copy(queue = queue)
        val player = exoPlayer ?: return
        // Append without resetting the current playback position
        scope.launch {
            val resolved = if (trackRepository.isPlayableStream(track)) {
                track
            } else {
                val url = withTimeoutOrNull(45_000) { trackRepository.resolveStream(track) }
                url?.let { track.copy(streamUrl = it) } ?: track
            }
            withContext(Dispatchers.Main) { player.addMediaItem(resolved.toMediaItem()) }
        }
    }

    fun removeFromQueue(index: Int) {
        val queue = _state.value.queue.toMutableList()
        if (index in queue.indices) {
            queue.removeAt(index)
            _state.value = _state.value.copy(queue = queue)
            val player = exoPlayer
            if (player != null && index < player.mediaItemCount) {
                player.removeMediaItem(index)
            }
        }
    }

    // --- Player.Listener callbacks ---

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        // isPlaying = false при каждой буферизации между треками (0.5–2 с).
        // Если отдавать это в UI напрямую, кнопка «прыгает» пауза→плей и
        // кажется, что плеер сам остановился. Для UI важно намерение.
        syncPlaybackIntent()
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        _state.value = _state.value.copy(isBuffering = playbackState == Player.STATE_BUFFERING)
        syncPlaybackIntent()
    }

    /** UI-состояние «играет» = пользователь хочет играть, а не момент буферизации. */
    private fun syncPlaybackIntent() {
        val player = exoPlayer ?: return
        val intendsToPlay = player.playWhenReady &&
            player.playbackState != Player.STATE_ENDED &&
            player.playbackState != Player.STATE_IDLE
        if (_state.value.isPlaying != intendsToPlay) {
            _state.value = _state.value.copy(isPlaying = intendsToPlay)
        }
    }

    override fun onPositionDiscontinuity(reason: Int) {
        super.onPositionDiscontinuity(reason)
        updatePosition()
    }

    override fun onPlayerError(error: PlaybackException) {
        Log.e(TAG, "Player error: ${error.errorCode} - ${error.message} " +
            "item=${exoPlayer?.currentMediaItem?.localConfiguration?.uri?.toString()?.take(140)}")

        val currentTrack = _state.value.currentTrack
        val diagnostics = if (currentTrack != null) {
            val scheme = drmEngine.detectDrmScheme(currentTrack.streamUrl)
            drmEngine.diagnoseLicenseError(scheme, error.errorCode, error.message ?: "")
        } else null

        _state.value = _state.value.copy(
            isPlaying = false,
            error = diagnostics?.errorReason ?: error.message ?: "Ошибка воспроизведения"
        )

        // Auto-recovery: retry once from a different source instead of dying on the error
        val failed = _state.value.currentTrack ?: return
        if (recoveredIds.add(failed.id)) {
            scope.launch {
                val alternative = trackRepository.findAlternative(failed)
                val url = if (alternative != null && trackRepository.isPlayableStream(alternative)) {
                    alternative.streamUrl
                } else {
                    withTimeoutOrNull(30_000) {
                        (alternative ?: failed).let { trackRepository.resolveStream(it) }
                    }
                }
                if (!url.isNullOrBlank()) {
                    val player = exoPlayer ?: return@launch
                    val replacement = (alternative ?: failed).copy(streamUrl = url)
                    withContext(Dispatchers.Main) {
                        // Меняем только текущий элемент очереди, а не весь плейлист:
                        // иначе после ошибки терялись все следующие треки и
                        // автопереход переставал работать.
                        val index = player.currentMediaItemIndex
                        if (index in 0 until player.mediaItemCount) {
                            player.replaceMediaItem(index, replacement.toMediaItem())
                            player.prepare()
                            player.play()
                        } else {
                            player.setMediaItem(replacement.toMediaItem())
                            player.prepare()
                            player.play()
                        }
                    }
                    val queueNow = _state.value.queue.toMutableList()
                    val qIndex = queueNow.indexOfFirst { it.id == failed.id }
                    if (qIndex in queueNow.indices) {
                        queueNow[qIndex] = replacement
                    }
                    _state.value = _state.value.copy(
                        currentTrack = replacement,
                        queue = queueNow,
                        error = null
                    )
                } else {
                    // Nothing playable for this track: keep the queue moving
                    // instead of stopping playback on the whole service.
                    withContext(Dispatchers.Main) {
                        val player = exoPlayer ?: return@withContext
                        if (player.hasNextMediaItem()) player.seekToNext()
                    }
                }
            }
        }
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        updatePosition()
        val queue = _state.value.queue
        val index = exoPlayer?.currentMediaItemIndex ?: 0
        if (index in queue.indices) {
            val item = queue[index]
            _state.value = _state.value.copy(currentTrack = item)
            if (!trackRepository.isPlayableStream(item)) {
                ensureCurrentResolved(index, item)
            } else {
                // Текущий трек играет — заранее готовим следующий, чтобы переход
                // был без «дозагрузки».
                prefetchNext(index + 1)
            }
        }
    }

    /** Готовим поток для трека впереди очереди, пока играет текущий. */
    private fun prefetchNext(index: Int) {
        val queue = _state.value.queue
        if (index !in queue.indices) return
        val next = queue[index]
        if (trackRepository.isPlayableStream(next)) return
        if (!resolvingIds.add(next.id)) return
        val generation = queueGeneration
        scope.launch {
            try {
                val resolved = resolveTrack(next) ?: return@launch
                if (generation != queueGeneration) return@launch
                val player = exoPlayer ?: return@launch
                withContext(Dispatchers.Main) {
                    if (generation != queueGeneration) return@withContext
                    if (index < player.mediaItemCount) {
                        player.replaceMediaItem(index, resolved.toMediaItem())
                    }
                    val current = _state.value.queue.toMutableList()
                    if (index in current.indices) {
                        current[index] = resolved
                        _state.value = _state.value.copy(queue = current)
                    }
                }
            } catch (_: Exception) {
            } finally {
                resolvingIds.remove(next.id)
            }
        }
    }

    /**
     * A 30 s preview slipped into the current slot (queue resolved in the background
     * and the user skipped faster). Pause it, resolve a full stream, replace the item.
     * If nothing full exists — skip to the next track instead of playing the clip.
     */
    private fun ensureCurrentResolved(index: Int, item: Track) {
        if (!resolvingIds.add(item.id)) return
        val generation = queueGeneration
        scope.launch {
            var shouldPlay = true
            try {
                withContext(Dispatchers.Main) {
                    val player = exoPlayer ?: return@withContext
                    if (player.currentMediaItemIndex == index &&
                        player.currentMediaItem?.mediaId == item.id
                    ) {
                        // Пауза нужна только чтобы не играть 30-секундный превью,
                        // пока ищем полный поток. Намерение пользователя
                        // запоминаем и возвращаем после подмены.
                        shouldPlay = player.playWhenReady
                        player.pause()
                    }
                }
                val resolved = resolveTrack(item)
                withContext(Dispatchers.Main) {
                    val player = exoPlayer ?: return@withContext
                    if (generation != queueGeneration) return@withContext
                    val stillCurrent = player.currentMediaItemIndex == index &&
                        player.currentMediaItem?.mediaId == item.id
                    if (!stillCurrent) return@withContext
                    if (resolved != null) {
                        player.replaceMediaItem(index, resolved.toMediaItem())
                        val currentQueue = _state.value.queue.toMutableList()
                        if (index in currentQueue.indices) {
                            currentQueue[index] = resolved
                            _state.value = _state.value.copy(queue = currentQueue)
                        }
                        player.playWhenReady = shouldPlay
                    } else {
                        // Трек вообще не разворачивается — идём дальше, но
                        // сохраняем намерение играть, иначе очередь «встанет».
                        player.playWhenReady = shouldPlay
                        if (player.hasNextMediaItem()) player.seekToNext()
                    }
                }
            } finally {
                resolvingIds.remove(item.id)
            }
        }
    }

    // --- Helpers ---

    private fun updatePosition() {
        val player = exoPlayer ?: return
        _state.value = _state.value.copy(
            positionMs = player.currentPosition,
            durationMs = player.duration.coerceAtLeast(0)
        )
    }

    fun pollPosition() = updatePosition()

    private fun Track.toMediaItem(): MediaItem {
        Log.d(TAG, "mediaItem[${source.name}] preview=${trackRepository.isPreviewStream(this)} ${streamUrl.take(90)}")
        return MediaItem.Builder()
            .setMediaId(id)
            .setUri(if (streamUrl.isNotBlank()) Uri.parse(streamUrl) else Uri.EMPTY)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setAlbumTitle(album)
                    .setArtworkUri(coverUrl.ifBlank { null }?.let { Uri.parse(it) })
                    .build()
            )
            .build()
    }

    fun getMediaSession(): MediaSession? = mediaSession
}
