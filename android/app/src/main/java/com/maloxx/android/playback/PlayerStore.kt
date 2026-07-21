package com.maloxx.android.playback

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import com.maloxx.android.data.model.Song
import com.maloxx.android.data.netease.APIException
import com.maloxx.android.data.netease.NeteaseAPI
import com.maloxx.android.data.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/**
 * Central playback controller. Ported from MeloX/Core/Playback/PlayerStore.swift.
 *
 * Owns an in-process ExoPlayer and a MediaSession (for lock-screen / Bluetooth
 * controls) and exposes an immutable [State] flow for Compose to observe.
 */
class PlayerStore(
    private val context: Context,
    private val api: NeteaseAPI,
    private val settings: AppSettings
) {
    data class State(
        val currentSong: Song? = null,
        val isPlaying: Boolean = false,
        val progress: Double = 0.0,
        val duration: Double = 0.0,
        val isLoading: Boolean = false,
        val errorMessage: String? = null,
        val volume: Float = 1f,
        val repeatMode: RepeatMode = RepeatMode.OFF,
        val queue: List<Song> = emptyList(),
        val currentIndex: Int = 0,
        val isShuffled: Boolean = false
    ) {
        val hasCurrentSong: Boolean get() = currentSong != null
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val queue = PlaybackQueue()
    private var loadGeneration = 0
    private var currentFailureAttempt = 0
    private var tickerJob: Job? = null

    private val player: ExoPlayer = ExoPlayer.Builder(context).build()
    private var mediaSession: MediaSession? = null

    init {
        player.addListener(object : Player.Listener {
            override fun onIsLoadingChanged(isLoading: Boolean) {
                _state.value = _state.value.copy(isLoading = isLoading)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.value = _state.value.copy(
                    isPlaying = isPlaying,
                    errorMessage = if (isPlaying) null else _state.value.errorMessage
                )
                if (isPlaying) {
                    currentFailureAttempt = 0
                    startTicker()
                } else {
                    stopTicker()
                }
                updateNowPlaying()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_READY -> {
                        val duration = if (player.duration > 0) player.duration / 1000.0 else _state.value.duration
                        _state.value = _state.value.copy(
                            duration = duration,
                            isLoading = false
                        )
                        updateNowPlaying()
                    }
                    Player.STATE_ENDED -> handlePlaybackEnded()
                    Player.STATE_BUFFERING -> {
                        _state.value = _state.value.copy(isLoading = true)
                    }
                    Player.STATE_IDLE -> {
                        _state.value = _state.value.copy(isLoading = false)
                    }
                }
            }

            override fun onPlayerErrorChanged(error: androidx.media3.common.PlaybackException?) {
                if (error != null) {
                    _state.value = _state.value.copy(
                        errorMessage = error.localizedMessage ?: error.javaClass.simpleName,
                        isPlaying = false,
                        isLoading = false
                    )
                    advancePastFailure(currentFailureAttempt + 1)
                }
            }
        })
        player.volume = _state.value.volume

        // Lock-screen / Bluetooth metadata + basic play-pause control.
        runCatching {
            mediaSession = MediaSession.Builder(context, player).build()
        }
    }

    val queueSongs: List<Song> get() = queue.songs
    val currentIndexValue: Int get() = queue.currentIndex
    val isShuffledValue: Boolean get() = queue.isShuffled

    suspend fun play(song: Song, songs: List<Song>? = null) {
        if (!songs.isNullOrEmpty()) {
            val index = songs.indexOfFirst { it.id == song.id }.let { if (it < 0) 0 else it }
            queue.replace(songs, index)
        } else {
            val existing = queue.songs.indexOfFirst { it.id == song.id }
            if (existing >= 0) queue.select(existing)
            else queue.replace(listOf(song), 0)
        }
        loadCurrentSong(autoplay = true)
    }

    suspend fun playAll(songs: List<Song>) {
        if (songs.isEmpty()) return
        queue.replace(songs, 0)
        loadCurrentSong(autoplay = true)
    }

    fun togglePlayback() {
        if (_state.value.currentSong == null) return
        if (player.currentMediaItem != null) {
            if (player.isPlaying) {
                player.pause()
            } else {
                _state.value = _state.value.copy(errorMessage = null)
                player.play()
            }
        } else {
            scope.launch { retry() }
        }
    }

    suspend fun retry() {
        if (_state.value.currentSong == null) return
        loadCurrentSong(autoplay = true)
    }

    suspend fun next() {
        if (queue.songs.isEmpty()) return
        if (!queue.move(1, wraps = _state.value.repeatMode == RepeatMode.ALL)) {
            stopAtQueueEnd()
            return
        }
        loadCurrentSong(autoplay = true)
    }

    suspend fun previous() {
        if (queue.songs.isEmpty()) return
        if (settings.previousRestartsCurrentSong && _state.value.progress > 5) {
            seek(0.0)
            return
        }
        if (!queue.move(-1, wraps = _state.value.repeatMode == RepeatMode.ALL)) {
            seek(0.0)
            return
        }
        loadCurrentSong(autoplay = true)
    }

    suspend fun playFromQueue(index: Int) {
        if (!queue.select(index)) return
        loadCurrentSong(autoplay = true)
    }

    fun seek(seconds: Double) {
        val maximum = if (_state.value.duration > 0) _state.value.duration
        else (_state.value.currentSong?.durationMS ?: 0) / 1000.0
        val clamped = seconds.coerceIn(0.0, maximum)
        player.seekTo((clamped * 1000).toLong())
        _state.value = _state.value.copy(progress = clamped)
        updateNowPlaying()
    }

    fun setVolume(value: Float) {
        val v = value.coerceIn(0f, 1f)
        player.volume = v
        _state.value = _state.value.copy(volume = v)
    }

    fun cycleRepeatMode() {
        _state.value = _state.value.copy(repeatMode = _state.value.repeatMode.next)
    }

    fun toggleShuffle() {
        queue.toggleShuffle()
        _state.value = _state.value.copy(
            isShuffled = queue.isShuffled,
            queue = queue.songs,
            currentIndex = queue.currentIndex
        )
    }

    private suspend fun loadCurrentSong(autoplay: Boolean, startAt: Double = 0.0, failureAttempt: Int = 0) {
        val song = queue.currentSong ?: return
        loadGeneration += 1
        val generation = loadGeneration
        currentFailureAttempt = failureAttempt
        val durationSeconds = song.durationMS / 1000.0

        _state.value = _state.value.copy(
            currentSong = song,
            progress = maxOf(0.0, startAt),
            duration = durationSeconds,
            isLoading = true,
            isPlaying = false,
            errorMessage = null,
            queue = queue.songs,
            currentIndex = queue.currentIndex,
            isShuffled = queue.isShuffled
        )
        player.clearMediaItems()
        updateNowPlaying()

        try {
            val source = api.playbackSource(song.id)
            if (generation != loadGeneration || _state.value.currentSong?.id != song.id) return

            val mediaItem = MediaItem.Builder()
                .setUri(source.url)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(song.name)
                        .setArtist(song.artistText)
                        .setAlbumTitle(song.album?.name)
                        .setArtworkUri(song.album?.artworkURL?.let { android.net.Uri.parse(it) })
                        .build()
                )
                .build()
            player.setMediaItem(mediaItem, (startAt * 1000).toLong().coerceAtLeast(0))
            player.prepare()
            if (autoplay) player.play()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (generation != loadGeneration || _state.value.currentSong?.id != song.id) return
            _state.value = _state.value.copy(
                isLoading = false,
                isPlaying = false,
                errorMessage = e.message ?: e.javaClass.simpleName
            )
            updateNowPlaying()
            if (autoplay) advancePastFailure(failureAttempt + 1)
        }
    }

    private fun advancePastFailure(attempt: Int) {
        if (attempt >= queue.songs.size) {
            player.clearMediaItems()
            _state.value = _state.value.copy(isLoading = false, isPlaying = false)
            return
        }
        if (!queue.move(1, wraps = _state.value.repeatMode == RepeatMode.ALL)) {
            _state.value = _state.value.copy(isLoading = false, isPlaying = false)
            return
        }
        scope.launch { loadCurrentSong(autoplay = true, failureAttempt = attempt) }
    }

    private fun handlePlaybackEnded() {
        if (_state.value.repeatMode == RepeatMode.ONE) {
            player.seekTo(0)
            player.play()
            return
        }
        scope.launch { next() }
    }

    private fun stopAtQueueEnd() {
        player.pause()
        player.seekTo(0)
        _state.value = _state.value.copy(progress = 0.0, isPlaying = false, isLoading = false)
        updateNowPlaying()
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (true) {
                delay(500)
                if (!player.isPlaying) break
                val pos = player.currentPosition / 1000.0
                _state.value = _state.value.copy(progress = pos)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun updateNowPlaying() {
        // MediaSession auto-syncs metadata from the player's current MediaItem,
        // so no explicit notification update is required here.
    }

    fun release() {
        stopTicker()
        mediaSession?.release()
        mediaSession = null
        player.release()
    }
}
