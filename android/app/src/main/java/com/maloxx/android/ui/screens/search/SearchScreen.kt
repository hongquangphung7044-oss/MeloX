package com.maloxx.android.ui.screens.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.maloxx.android.data.model.SearchPayload
import com.maloxx.android.data.netease.SearchKind
import com.maloxx.android.ui.components.AlbumCard
import com.maloxx.android.ui.components.ArtistCard
import com.maloxx.android.ui.components.EmptyState
import com.maloxx.android.ui.components.LoadingState
import com.maloxx.android.ui.components.PlaylistCard
import com.maloxx.android.ui.components.TrackRow

@Composable
fun SearchScreen(
    onNavigatePlaylist: (Int) -> Unit,
    onNavigateAlbum: (Int) -> Unit,
    onNavigateArtist: (Int) -> Unit,
    onPlaySong: (com.maloxx.android.data.model.Song, List<com.maloxx.android.data.model.Song>) -> Unit
) {
    val container = androidx.compose.ui.platform.LocalContext.current.applicationContext
        as com.maloxx.android.MeloXApplication
    val api = container.container.api

    var query by remember { mutableStateOf("") }
    var activeQuery by remember { mutableStateOf("") }
    var selectedTabIndex by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var payload by remember { mutableStateOf<SearchPayload?>(null) }
    val tabs = SearchKind.entries

    LaunchedEffect(activeQuery) {
        if (activeQuery.isBlank()) {
            payload = null
            return@LaunchedEffect
        }
        loading = true
        try {
            payload = api.search(activeQuery, tabs[selectedTabIndex], limit = 30)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            payload = null
        } finally {
            loading = false
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(top = 8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("搜索歌曲、专辑、歌手、歌单") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { activeQuery = query.trim() })
        )

        Spacer(Modifier.height(8.dp))

        if (activeQuery.isBlank()) {
            EmptyState("输入关键词以搜索", Modifier.fillMaxSize())
            return@Column
        }

        TabRow(
            selectedTabIndex = selectedTabIndex,
            containerColor = MaterialTheme.colorScheme.background
        ) {
            tabs.forEachIndexed { index, kind ->
                Tab(
                    selected = selectedTabIndex == index,
                    onClick = {
                        selectedTabIndex = index
                        if (activeQuery.isNotBlank()) {
                            loading = true
                            // Re-trigger search for the new tab
                            activeQuery = activeQuery
                        }
                    },
                    text = { Text(kind.title) }
                )
            }
        }

        if (loading) {
            LoadingState("正在搜索")
            return@Column
        }

        val current = payload
        if (current == null) {
            EmptyState("没有结果", Modifier.fillMaxSize())
            return@Column
        }

        when (tabs[selectedTabIndex]) {
            SearchKind.SONGS -> {
                val songs = current.songs.orEmpty()
                if (songs.isEmpty()) EmptyState("没有歌曲", Modifier.fillMaxSize())
                else LazyColumn {
                    items(songs) { song ->
                        TrackRow(
                            song = song,
                            onClick = { onPlaySong(song, songs) }
                        )
                    }
                }
            }

            SearchKind.ALBUMS -> {
                val albums = current.albums.orEmpty()
                if (albums.isEmpty()) EmptyState("没有专辑", Modifier.fillMaxSize())
                else androidx.compose.foundation.lazy.LazyColumn(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(albums) { album ->
                        AlbumCard(
                            album = album,
                            onClick = { onNavigateAlbum(album.id) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            SearchKind.ARTISTS -> {
                val artists = current.artists.orEmpty()
                if (artists.isEmpty()) EmptyState("没有歌手", Modifier.fillMaxSize())
                else androidx.compose.foundation.lazy.LazyColumn(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(artists) { artist ->
                        ArtistCard(
                            artist = artist,
                            onClick = { onNavigateArtist(artist.id) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            SearchKind.PLAYLISTS -> {
                val playlists = current.playlists.orEmpty()
                if (playlists.isEmpty()) EmptyState("没有歌单", Modifier.fillMaxSize())
                else androidx.compose.foundation.lazy.LazyColumn(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(playlists) { playlist ->
                        PlaylistCard(
                            playlist = playlist,
                            onClick = { onNavigatePlaylist(playlist.id) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}
