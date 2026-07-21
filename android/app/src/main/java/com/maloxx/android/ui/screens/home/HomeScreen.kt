package com.maloxx.android.ui.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.maloxx.android.data.model.Album
import com.maloxx.android.data.model.Artist
import com.maloxx.android.data.model.LoadingPhase
import com.maloxx.android.data.model.Playlist
import com.maloxx.android.ui.components.AlbumCard
import com.maloxx.android.ui.components.ArtistCard
import com.maloxx.android.ui.components.EmptyState
import com.maloxx.android.ui.components.ErrorState
import com.maloxx.android.ui.components.LoadingState
import com.maloxx.android.ui.components.PlaylistCard
import com.maloxx.android.ui.components.SectionTitle
import com.maloxx.android.ui.navigation.albumRoute
import com.maloxx.android.ui.navigation.artistRoute
import com.maloxx.android.ui.navigation.dailySongsRoute
import com.maloxx.android.ui.navigation.newAlbumsRoute
import com.maloxx.android.ui.navigation.playlistRoute

@Composable
fun HomeScreen(
    onNavigatePlaylist: (Int) -> Unit,
    onNavigateAlbum: (Int) -> Unit,
    onNavigateArtist: (Int) -> Unit,
    onNavigateDailySongs: () -> Unit,
    onNavigateNewAlbums: () -> Unit
) {
    val container = androidx.compose.ui.platform.LocalContext.current.applicationContext
        as com.maloxx.android.MeloXApplication
    val api = container.container.api

    var phase by remember { mutableStateOf(LoadingPhase.Loading) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var recommended by remember { mutableStateOf<List<Playlist>>(emptyList()) }
    var albums by remember { mutableStateOf<List<Album>>(emptyList()) }
    var charts by remember { mutableStateOf<List<Playlist>>(emptyList()) }
    var artists by remember { mutableStateOf<List<Artist>>(emptyList()) }
    var reloadToken by remember { mutableStateOf(0) }

    val hasContent = recommended.isNotEmpty() || albums.isNotEmpty() ||
        charts.isNotEmpty() || artists.isNotEmpty()

    LaunchedEffect(reloadToken) {
        if (phase == LoadingPhase.Loaded && hasContent) return@LaunchedEffect
        if (!hasContent) phase = LoadingPhase.Loading
        try {
            val recsDeferred = kotlinx.coroutines.async { api.recommendedPlaylists(12) }
            val albumsDeferred = kotlinx.coroutines.async { runCatching { api.newAlbums(10) }.getOrNull() }
            val chartsDeferred = kotlinx.coroutines.async { runCatching { api.toplists() }.getOrNull() }
            val artistsDeferred = kotlinx.coroutines.async { runCatching { api.topArtists() }.getOrNull() }

            recommended = recsDeferred.await()
            albums = albumsDeferred.await() ?: emptyList()
            charts = chartsDeferred.await()?.take(10) ?: emptyList()
            artists = artistsDeferred.await()?.take(10) ?: emptyList()
            phase = LoadingPhase.Loaded
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            errorMessage = e.message ?: e.javaClass.simpleName
            phase = LoadingPhase.Failed
        }
    }

    when {
        !hasContent && phase == LoadingPhase.Loading -> LoadingState("正在为你挑选音乐")
        !hasContent && phase == LoadingPhase.Failed ->
            ErrorState(message = errorMessage ?: "加载失败") { reloadToken += 1 }
        !hasContent -> EmptyState("暂无推荐")
        else -> Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 96.dp)
        ) {
            val featured = recommended.take(3)
            if (featured.isNotEmpty()) {
                SectionTitle("每日精选")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(featured) { playlist ->
                        PlaylistCard(
                            playlist = playlist,
                            onClick = { onNavigatePlaylist(playlist.id) },
                            modifier = Modifier.width(280.dp)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            if (recommended.drop(3).isNotEmpty()) {
                SectionTitle("为你推荐")
                HorizontalPlaylists(
                    playlists = recommended.drop(3),
                    onClick = onNavigatePlaylist
                )
            }

            if (charts.isNotEmpty()) {
                SectionTitle("热门排行")
                HorizontalPlaylists(playlists = charts, onClick = onNavigatePlaylist)
            }

            if (albums.isNotEmpty()) {
                SectionTitle("新碟上架", trailing = {
                    androidx.compose.material3.TextButton(onClick = onNavigateNewAlbums) {
                        Text("查看全部")
                    }
                })
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(albums) { album ->
                        AlbumCard(album, onClick = { onNavigateAlbum(album.id) })
                    }
                }
            }

            if (artists.isNotEmpty()) {
                SectionTitle("热门歌手")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(artists) { artist ->
                        ArtistCard(artist, onClick = { onNavigateArtist(artist.id) })
                    }
                }
            }
        }
    }
}

@Composable
private fun HorizontalPlaylists(
    playlists: List<Playlist>,
    onClick: (Int) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(playlists) { playlist ->
            PlaylistCard(playlist, onClick = { onClick(playlist.id) })
        }
    }
    Spacer(Modifier.height(8.dp))
}
