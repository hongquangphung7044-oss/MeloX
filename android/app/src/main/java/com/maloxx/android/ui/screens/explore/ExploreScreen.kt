package com.maloxx.android.ui.screens.explore

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.maloxx.android.MeloXApplication
import com.maloxx.android.data.model.LoadingPhase
import com.maloxx.android.data.model.Playlist
import com.maloxx.android.ui.components.ErrorState
import com.maloxx.android.ui.components.LoadingState
import com.maloxx.android.ui.components.PlaylistCard

private val EXPLORE_CATEGORIES = listOf(
    "推荐歌单",
    "排行榜",
    "精品歌单",
    "华语",
    "流行",
    "摇滚",
    "民谣",
    "电子",
    "说唱",
    "轻音乐",
    "爵士",
    "乡村",
    "古典"
)

@Composable
fun ExploreScreen(onNavigatePlaylist: (Int) -> Unit) {
    val container = LocalContext.current.applicationContext as MeloXApplication
    val api = container.container.api

    var phase by remember { mutableStateOf(LoadingPhase.Loading) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var playlists by remember { mutableStateOf<List<Playlist>>(emptyList()) }
    var selectedCategory by remember { mutableStateOf("推荐歌单") }
    var reloadToken by remember { mutableStateOf(0) }

    LaunchedEffect(selectedCategory, reloadToken) {
        phase = LoadingPhase.Loading
        try {
            playlists = api.playlists(selectedCategory, limit = 50)
            phase = LoadingPhase.Loaded
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            errorMessage = e.message ?: e.javaClass.simpleName
            phase = LoadingPhase.Failed
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        CategoryChips(
            categories = EXPLORE_CATEGORIES,
            selected = selectedCategory,
            onSelect = { selectedCategory = it }
        )
        when (phase) {
            LoadingPhase.Loading -> LoadingState("正在加载歌单")
            LoadingPhase.Failed ->
                ErrorState(message = errorMessage ?: "加载失败") { reloadToken += 1 }
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                gridItems(playlists) { playlist ->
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

@Composable
private fun CategoryChips(
    categories: List<String>,
    selected: String,
    onSelect: (String) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(categories) { category ->
            val isSelected = category == selected
            AssistChip(
                onClick = { onSelect(category) },
                label = { Text(category) },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = if (isSelected)
                        MaterialTheme.colorScheme.primary
                    else
                        MaterialTheme.colorScheme.surfaceVariant,
                    labelColor = if (isSelected)
                        MaterialTheme.colorScheme.onPrimary
                    else
                        MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    }
}
