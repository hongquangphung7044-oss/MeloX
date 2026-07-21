package com.maloxx.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.maloxx.android.data.model.Song
import com.maloxx.android.ui.screens.detail.AlbumDetailScreen
import com.maloxx.android.ui.screens.detail.ArtistDetailScreen
import com.maloxx.android.ui.screens.detail.DailySongsScreen
import com.maloxx.android.ui.screens.detail.NewAlbumsScreen
import com.maloxx.android.ui.screens.detail.PlaylistDetailScreen
import com.maloxx.android.ui.screens.explore.ExploreScreen
import com.maloxx.android.ui.screens.home.HomeScreen
import com.maloxx.android.ui.screens.library.LibraryScreen
import com.maloxx.android.ui.screens.player.MiniPlayer
import com.maloxx.android.ui.screens.player.NowPlayingScreen
import com.maloxx.android.ui.screens.search.SearchScreen
import com.maloxx.android.ui.screens.settings.SettingsScreen
import com.maloxx.android.ui.theme.MeloXTheme
import kotlinx.coroutines.launch

@UnstableApi
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as MeloXApplication).container
        container.library.refresh()
        setContent {
            MeloXTheme {
                MeloXApp()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // Player is owned by the container; release when activity finishes to
        // reclaim audio focus and ExoPlayer resources.
        if (isFinishing) {
            (application as MeloXApplication).container.player.release()
        }
    }
}

@UnstableApi
@Composable
private fun MeloXApp() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val scope = rememberCoroutineScope()

    val onPlaySong: (Song, List<Song>) -> Unit = { song, songs ->
        scope.launch {
            (LocalContext.current.applicationContext as MeloXApplication)
                .container.player.play(song, songs)
        }
    }

    val onOpenNowPlaying: () -> Unit = { navController.navigate("nowPlaying") }

    Scaffold(
        bottomBar = {
            Column {
                // Mini player sits just above the tab bar; hide it inside the
                // full-screen now-playing screen.
                val container = (LocalContext.current.applicationContext as MeloXApplication).container
                val state by container.player.state.collectAsState()
                if (state.currentSong != null && currentRoute != "nowPlaying") {
                    MiniPlayer(onClick = onOpenNowPlaying)
                }
                val tabs = com.maloxx.android.ui.navigation.TopTab.entries
                val topLevelRoutes = tabs.map { it.route }.toSet()
                val showTabBar = currentRoute in topLevelRoutes
                if (showTabBar) {
                    NavigationBar(containerColor = androidx.compose.material3.MaterialTheme.colorScheme.background) {
                        tabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (!selected) {
                                        navController.navigate(tab.route) {
                                            popUpTo(navController.graph.startDestinationId) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "tab/home",
            modifier = Modifier.padding(innerPadding)
        ) {
            composable("tab/home") {
                HomeScreen(
                    onNavigatePlaylist = { navController.navigate("playlist/$it") },
                    onNavigateAlbum = { navController.navigate("album/$it") },
                    onNavigateArtist = { navController.navigate("artist/$it") },
                    onNavigateDailySongs = { navController.navigate("dailySongs") },
                    onNavigateNewAlbums = { navController.navigate("newAlbums") }
                )
            }
            composable("tab/explore") {
                ExploreScreen(onNavigatePlaylist = { navController.navigate("playlist/$it") })
            }
            composable("tab/library") {
                LibraryScreen(
                    onNavigatePlaylist = { navController.navigate("playlist/$it") },
                    onNavigateLogin = { navController.navigate("tab/settings") },
                    onPlaySong = onPlaySong
                )
            }
            composable("tab/search") {
                SearchScreen(
                    onNavigatePlaylist = { navController.navigate("playlist/$it") },
                    onNavigateAlbum = { navController.navigate("album/$it") },
                    onNavigateArtist = { navController.navigate("artist/$it") },
                    onPlaySong = onPlaySong
                )
            }
            composable("tab/settings") {
                SettingsScreen()
            }

            composable(
                route = "playlist/{id}",
                arguments = listOf(navArgument("id") { type = NavType.IntType })
            ) { entry ->
                PlaylistDetailScreen(
                    id = entry.arguments?.getInt("id") ?: 0,
                    onPlaySong = onPlaySong
                )
            }
            composable(
                route = "album/{id}",
                arguments = listOf(navArgument("id") { type = NavType.IntType })
            ) { entry ->
                AlbumDetailScreen(
                    id = entry.arguments?.getInt("id") ?: 0,
                    onPlaySong = onPlaySong
                )
            }
            composable(
                route = "artist/{id}",
                arguments = listOf(navArgument("id") { type = NavType.IntType })
            ) { entry ->
                ArtistDetailScreen(
                    id = entry.arguments?.getInt("id") ?: 0,
                    onNavigateAlbum = { navController.navigate("album/$it") },
                    onPlaySong = onPlaySong
                )
            }
            composable("dailySongs") {
                DailySongsScreen(onPlaySong = onPlaySong)
            }
            composable("newAlbums") {
                NewAlbumsScreen(onNavigateAlbum = { navController.navigate("album/$it") })
            }
            composable("nowPlaying") {
                NowPlayingScreen(onClose = { navController.popBackStack() })
            }
        }
    }
}
