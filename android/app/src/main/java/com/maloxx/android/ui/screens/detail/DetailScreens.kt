package com.maloxx.android.ui.screens.detail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.maloxx.android.data.model.LoadingPhase
import com.maloxx.android.data.model.Playlist
import com.maloxx.android.ui.components.Artwork
import com.maloxx.android.ui.components.EmptyState
import com.maloxx.android.ui.components.ErrorState
import com.maloxx.android.ui.components.LoadingState
import com.maloxx.android.ui.components.TrackRow

@Composable
fun PlaylistDetailScreen(
    id: Int,
    onPlaySong: (com.maloxx.android.data.model.Song, List<com.maloxx.android.data.model.Song>) -> Unit
) {
    val container = androidx.compose.ui.platform.LocalContext.current.applicationContext
        as com.maloxx.android.MeloXApplication
    val api = container.container.api

    var phase by remember { mutableStateOf(LoadingPhase.Loading) }
    var playlist by remember { mutableStateOf<Playlist?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var reloadToken by remember { mutableStateOf(0) }

    LaunchedEffect(id, reloadToken) {
        phase = LoadingPhase.Loading
        try {
            playlist = api.playlist(id)
            phase = LoadingPhase.Loaded
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            errorMessage = e.message ?: e.javaClass.simpleName
            phase = LoadingPhase.Failed
        }
    }

    when (phase) {
        LoadingPhase.Loading -> LoadingState()
        LoadingPhase.Failed -> ErrorState(errorMessage ?: "加载失败") { reloadToken += 1 }
        else -> {
            val current = playlist
            if (current == null) {
                EmptyState("歌单不存在")
                return
            }
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                item {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Artwork(
                                url = current.artworkURL,
                                modifier = Modifier.size(120.dp),
                                cornerRadius = 12
                            )
                            Spacer(Modifier.width(16.dp))
                            Column {
                                Text(
                                    current.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "by ${current.creator?.nickname ?: "网易云音乐"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "${current.trackCount} 首",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (current.tracks.isNotEmpty()) {
                            Spacer(Modifier.height(16.dp))
                            Button(
                                onClick = { onPlaySong(current.tracks.first(), current.tracks) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("播放全部")
                            }
                        }
                    }
                }
                items(current.tracks) { song ->
                    TrackRow(
                        song = song,
                        onClick = { onPlaySong(song, current.tracks) }
                    )
                }
            }
        }
    }
}

@Composable
fun AlbumDetailScreen(
    id: Int,
    onPlaySong: (com.maloxx.android.data.model.Song, List<com.maloxx.android.data.model.Song>) -> Unit
) {
    val container = androidx.compose.ui.platform.LocalContext.current.applicationContext
        as com.maloxx.android.MeloXApplication
    val api = container.container.api

    var phase by remember { mutableStateOf(LoadingPhase.Loading) }
    var album by remember { mutableStateOf<com.maloxx.android.data.model.Album?>(null) }
    var songs by remember { mutableStateOf<List<com.maloxx.android.data.model.Song>>(emptyList()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var reloadToken by remember { mutableStateOf(0) }

    LaunchedEffect(id, reloadToken) {
        phase = LoadingPhase.Loading
        try {
            val (loadedAlbum, loadedSongs) = api.album(id)
            album = loadedAlbum
            songs = loadedSongs
            phase = LoadingPhase.Loaded
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            errorMessage = e.message ?: e.javaClass.simpleName
            phase = LoadingPhase.Failed
        }
    }

    when (phase) {
        LoadingPhase.Loading -> LoadingState()
        LoadingPhase.Failed -> ErrorState(errorMessage ?: "加载失败") { reloadToken += 1 }
        else -> {
            val current = album ?: run {
                EmptyState("专辑不存在")
                return
            }
            LazyColumn(Modifier.fillMaxSize()) {
                item {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Artwork(
                                url = current.artworkURL,
                                modifier = Modifier.size(120.dp),
                                cornerRadius = 12
                            )
                            Spacer(Modifier.width(16.dp))
                            Column {
                                Text(
                                    current.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    current.artistText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (songs.isNotEmpty()) {
                            Spacer(Modifier.height(16.dp))
                            Button(
                                onClick = { onPlaySong(songs.first(), songs) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("播放全部")
                            }
                        }
                    }
                }
                items(songs) { song ->
                    TrackRow(song = song, onClick = { onPlaySong(song, songs) })
                }
            }
        }
    }
}

@Composable
fun ArtistDetailScreen(
    id: Int,
    onNavigateAlbum: (Int) -> Unit,
    onPlaySong: (com.maloxx.android.data.model.Song, List<com.maloxx.android.data.model.Song>) -> Unit
) {
    val container = androidx.compose.ui.platform.LocalContext.current.applicationContext
        as com.maloxx.android.MeloXApplication
    val api = container.container.api

    var phase by remember { mutableStateOf(LoadingPhase.Loading) }
    var artist by remember { mutableStateOf<com.maloxx.android.data.model.Artist?>(null) }
    var songs by remember { mutableStateOf<List<com.maloxx.android.data.model.Song>>(emptyList()) }
    var albums by remember { mutableStateOf<List<com.maloxx.android.data.model.Album>>(emptyList()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var reloadToken by remember { mutableStateOf(0) }

    LaunchedEffect(id, reloadToken) {
        phase = LoadingPhase.Loading
        try {
            val (a, s, al) = api.artist(id)
            artist = a
            songs = s
            albums = al
            phase = LoadingPhase.Loaded
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            errorMessage = e.message ?: e.javaClass.simpleName
            phase = LoadingPhase.Failed
        }
    }

    when (phase) {
        LoadingPhase.Loading -> LoadingState()
        LoadingPhase.Failed -> ErrorState(errorMessage ?: "加载失败") { reloadToken += 1 }
        else -> {
            val current = artist ?: run { EmptyState("歌手不存在"); return }
            LazyColumn(Modifier.fillMaxSize()) {
                item {
                    Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Artwork(
                            url = current.artworkURL,
                            modifier = Modifier.size(140.dp),
                            cornerRadius = 70
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(current.name, style = MaterialTheme.typography.titleLarge)
                    }
                }
                if (songs.isNotEmpty()) {
                    item {
                        Text(
                            "热门歌曲",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                    items(songs.take(15)) { song ->
                        TrackRow(song = song, onClick = { onPlaySong(song, songs.take(15)) })
                    }
                }
                if (albums.isNotEmpty()) {
                    item {
                        Text(
                            "专辑",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                    items(albums) { album ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNavigateAlbum(album.id) }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Artwork(url = album.artworkURL, modifier = Modifier.size(56.dp))
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(album.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(album.artistText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DailySongsScreen(
    onPlaySong: (com.maloxx.android.data.model.Song, List<com.maloxx.android.data.model.Song>) -> Unit
) {
    val container = androidx.compose.ui.platform.LocalContext.current.applicationContext
        as com.maloxx.android.MeloXApplication
    val api = container.container.api

    var phase by remember { mutableStateOf(LoadingPhase.Loading) }
    var songs by remember { mutableStateOf<List<com.maloxx.android.data.model.Song>>(emptyList()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var reloadToken by remember { mutableStateOf(0) }

    LaunchedEffect(reloadToken) {
        phase = LoadingPhase.Loading
        try {
            songs = api.dailySongs()
            phase = LoadingPhase.Loaded
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            errorMessage = e.message ?: e.javaClass.simpleName
            phase = LoadingPhase.Failed
        }
    }

    when (phase) {
        LoadingPhase.Loading -> LoadingState()
        LoadingPhase.Failed -> ErrorState(errorMessage ?: "加载失败") { reloadToken += 1 }
        else -> LazyColumn(Modifier.fillMaxSize()) {
            item {
                Text(
                    "每日推荐",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.padding(16.dp)
                )
            }
            items(songs) { song ->
                TrackRow(song = song, onClick = { onPlaySong(song, songs) })
            }
        }
    }
}

@Composable
fun NewAlbumsScreen(onNavigateAlbum: (Int) -> Unit) {
    val container = androidx.compose.ui.platform.LocalContext.current.applicationContext
        as com.maloxx.android.MeloXApplication
    val api = container.container.api

    var phase by remember { mutableStateOf(LoadingPhase.Loading) }
    var albums by remember { mutableStateOf<List<com.maloxx.android.data.model.Album>>(emptyList()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var reloadToken by remember { mutableStateOf(0) }

    LaunchedEffect(reloadToken) {
        phase = LoadingPhase.Loading
        try {
            albums = api.newAlbums(50)
            phase = LoadingPhase.Loaded
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            errorMessage = e.message ?: e.javaClass.simpleName
            phase = LoadingPhase.Failed
        }
    }

    when (phase) {
        LoadingPhase.Loading -> LoadingState()
        LoadingPhase.Failed -> ErrorState(errorMessage ?: "加载失败") { reloadToken += 1 }
        else -> LazyColumn(Modifier.fillMaxSize()) {
            item {
                Text(
                    "新碟上架",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.padding(16.dp)
                )
            }
            items(albums) { album ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigateAlbum(album.id) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Artwork(url = album.artworkURL, modifier = Modifier.size(64.dp))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(album.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(album.artistText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
