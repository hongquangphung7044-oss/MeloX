package com.maloxx.android.data

import com.maloxx.android.data.model.AccountProfile
import com.maloxx.android.data.model.LoadingPhase
import com.maloxx.android.data.model.Playlist
import com.maloxx.android.data.model.Song
import com.maloxx.android.data.netease.APIException
import com.maloxx.android.data.netease.NeteaseAPI
import com.maloxx.android.data.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/**
 * Account library state (profile, favorites, recent). Ported from
 * MeloX/Core/Library/LibraryStore.swift. Exposes immutable state snapshots via
 * StateFlow so Compose can observe changes.
 */
class LibraryStore(
    private val api: NeteaseAPI,
    private val settings: AppSettings
) {
    data class State(
        val profile: AccountProfile? = null,
        val favoriteSongs: List<Song> = emptyList(),
        val favoritePlaylists: List<Playlist> = emptyList(),
        val recentSongs: List<Song> = emptyList(),
        val phase: LoadingPhase = LoadingPhase.Loaded,
        val errorMessage: String? = null
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var loadedCookie: String? = null
    private var refreshingCookie: String? = null

    val isLoggedIn: Boolean get() = settings.cookie.trim().isNotEmpty()

    val ownedPlaylists: List<Playlist>
        get() {
            val userID = _state.value.profile?.id ?: return emptyList()
            return _state.value.favoritePlaylists.filter { it.creator?.userID == userID }
        }

    fun contains(song: Song): Boolean =
        _state.value.favoriteSongs.any { it.id == song.id }

    fun canUnsubscribe(playlist: Playlist): Boolean =
        playlist.creator?.userID != _state.value.profile?.id

    fun refresh(force: Boolean = false) {
        val cookie = settings.cookie.trim()
        if (cookie.isEmpty()) {
            clearAccountData()
            return
        }
        if (refreshingCookie == cookie) return
        if (!force && loadedCookie == cookie && _state.value.phase == LoadingPhase.Loaded) return

        scope.launch {
            if (loadedCookie != cookie) clearRemoteContent()
            refreshingCookie = cookie
            try {
                _state.value = _state.value.copy(phase = LoadingPhase.Loading, errorMessage = null)

                val loadedProfile = try {
                    api.accountProfile()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: APIException.NotLoggedIn) {
                    settings.clearAccount()
                    clearAccountData()
                    refreshingCookie = null
                    return@launch
                } catch (e: Exception) {
                    if (_state.value.profile == null) {
                        _state.value = _state.value.copy(
                            phase = LoadingPhase.Failed,
                            errorMessage = e.message ?: e.javaClass.simpleName
                        )
                    } else {
                        _state.value = _state.value.copy(
                            phase = LoadingPhase.Loaded,
                            errorMessage = "账号刷新失败：${e.message ?: e.javaClass.simpleName}"
                        )
                    }
                    refreshingCookie = null
                    return@launch
                }

                _state.value = _state.value.copy(profile = loadedProfile)
                loadedCookie = cookie

                val partialFailures = mutableListOf<String>()
                var loadedPlaylists: List<Playlist> = emptyList()
                try {
                    loadedPlaylists = api.userPlaylists(loadedProfile.id)
                    // NetEase returns "我喜欢的音乐" as the first playlist; the
                    // reference app hides it here and surfaces its songs above.
                    _state.value = _state.value.copy(
                        favoritePlaylists = loadedPlaylists.drop(1)
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    partialFailures += "歌单：${e.message ?: e.javaClass.simpleName}"
                }

                try {
                    val likedPlaylistID = loadedPlaylists.firstOrNull()?.id
                    val liked = api.likedSongs(loadedProfile.id, likedPlaylistID)
                    _state.value = _state.value.copy(favoriteSongs = liked)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    partialFailures += "收藏歌曲：${e.message ?: e.javaClass.simpleName}"
                }

                try {
                    val recent = api.recentSongs(loadedProfile.id)
                    _state.value = _state.value.copy(recentSongs = recent)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    partialFailures += "最近播放：${e.message ?: e.javaClass.simpleName}"
                }

                _state.value = _state.value.copy(
                    phase = LoadingPhase.Loaded,
                    errorMessage = if (partialFailures.isEmpty()) null
                    else "部分音乐库内容暂时无法读取。\n${partialFailures.joinToString("\n")}"
                )
            } finally {
                if (refreshingCookie == cookie) refreshingCookie = null
            }
        }
    }

    fun toggle(song: Song) {
        if (!isLoggedIn) {
            _state.value = _state.value.copy(errorMessage = APIException.NotLoggedIn.message)
            return
        }
        val wasLiked = contains(song)
        _state.value = _state.value.copy(
            favoriteSongs = if (wasLiked) {
                _state.value.favoriteSongs.filterNot { it.id == song.id }
            } else {
                listOf(song) + _state.value.favoriteSongs
            }
        )
        scope.launch {
            try {
                api.setSongLiked(song.id, !wasLiked)
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    favoriteSongs = if (wasLiked) {
                        listOf(song) + _state.value.favoriteSongs
                    } else {
                        _state.value.favoriteSongs.filterNot { it.id == song.id }
                    },
                    errorMessage = e.message ?: e.javaClass.simpleName
                )
            }
        }
    }

    fun toggle(playlist: Playlist) {
        if (!isLoggedIn) {
            _state.value = _state.value.copy(errorMessage = APIException.NotLoggedIn.message)
            return
        }
        val wasSubscribed = _state.value.favoritePlaylists.any { it.id == playlist.id }
        if (wasSubscribed && !canUnsubscribe(playlist)) return
        _state.value = _state.value.copy(
            favoritePlaylists = if (wasSubscribed) {
                _state.value.favoritePlaylists.filterNot { it.id == playlist.id }
            } else {
                listOf(playlist.copy(tracks = emptyList())) + _state.value.favoritePlaylists
            }
        )
        scope.launch {
            try {
                api.setPlaylistSubscribed(playlist.id, !wasSubscribed)
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    favoritePlaylists = if (wasSubscribed) {
                        listOf(playlist) + _state.value.favoritePlaylists
                    } else {
                        _state.value.favoritePlaylists.filterNot { it.id == playlist.id }
                    },
                    errorMessage = e.message ?: e.javaClass.simpleName
                )
            }
        }
    }

    suspend fun add(song: Song, toPlaylist: Playlist) {
        if (!isLoggedIn) throw APIException.NotLoggedIn
        if (toPlaylist.creator?.userID != _state.value.profile?.id) {
            throw IllegalStateException("只能向自己创建的歌单添加歌曲。")
        }
        api.addSong(song.id, toPlaylist.id)
    }

    fun clearAccountData() {
        loadedCookie = null
        clearRemoteContent()
        _state.value = _state.value.copy(phase = LoadingPhase.Loaded, errorMessage = null)
    }

    fun clearError() {
        _state.value = _state.value.copy(errorMessage = null)
    }

    private fun clearRemoteContent() {
        _state.value = _state.value.copy(
            profile = null,
            favoriteSongs = emptyList(),
            favoritePlaylists = emptyList(),
            recentSongs = emptyList()
        )
    }
}
