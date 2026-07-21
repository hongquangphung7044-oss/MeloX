package com.maloxx.android.ui.screens.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.maloxx.android.data.model.LoadingPhase
import com.maloxx.android.ui.components.Artwork
import com.maloxx.android.ui.components.EmptyState
import com.maloxx.android.ui.components.LoadingState
import com.maloxx.android.ui.components.TrackRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyRow
import com.maloxx.android.data.model.Playlist
import com.maloxx.android.data.model.Song
import com.maloxx.android.ui.components.PlaylistCard
import com.maloxx.android.ui.components.SectionTitle

@Composable
fun LibraryScreen(
    onNavigatePlaylist: (Int) -> Unit,
    onNavigateLogin: () -> Unit,
    onPlaySong: (Song, List<Song>) -> Unit
) {
    val container = androidx.compose.ui.platform.LocalContext.current.applicationContext
        as com.maloxx.android.MeloXApplication
    val library = container.container.library
    val state by library.state.collectAsState()

    if (!library.isLoggedIn) {
        NotLoggedInState(onNavigateLogin)
        return
    }

    when (state.phase) {
        LoadingPhase.Loading -> LoadingState("正在读取音乐库")
        else -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 96.dp)
        ) {
            if (state.favoritePlaylists.isNotEmpty()) {
                item {
                    SectionTitle("我的歌单")
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(state.favoritePlaylists) { playlist ->
                            PlaylistCard(
                                playlist = playlist,
                                onClick = { onNavigatePlaylist(playlist.id) }
                            )
                        }
                    }
                }
            }

            if (state.recentSongs.isNotEmpty()) {
                item { SectionTitle("最近播放") }
                items(state.recentSongs.take(30)) { song ->
                    TrackRow(
                        song = song,
                        onClick = { onPlaySong(song, state.recentSongs) }
                    )
                }
            }

            if (state.favoriteSongs.isNotEmpty()) {
                item { SectionTitle("我喜欢的音乐") }
                items(state.favoriteSongs) { song ->
                    TrackRow(
                        song = song,
                        onClick = { onPlaySong(song, state.favoriteSongs) }
                    )
                }
            }

            if (state.favoriteSongs.isEmpty() && state.favoritePlaylists.isEmpty()
                && state.recentSongs.isEmpty()
            ) {
                item {
                    EmptyState("音乐库为空", Modifier.fillMaxSize())
                }
            }
        }
    }
}

@Composable
private fun NotLoggedInState(onNavigateLogin: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "登录网易云音乐",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "登录后查看收藏歌曲、歌单和最近播放",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(16.dp))
        androidx.compose.material3.Button(onClick = onNavigateLogin) {
            Text("去登录")
        }
    }
}
