package com.maloxx.android.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.graphics.vector.ImageVector

enum class TopTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("tab/home", "首页", Icons.Rounded.Home, Icons.Outlined.Home),
    EXPLORE("tab/explore", "发现", Icons.Rounded.Explore, Icons.Outlined.Explore),
    LIBRARY("tab/library", "音乐库", Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic),
    SEARCH("tab/search", "搜索", Icons.Rounded.Search, Icons.Outlined.Search),
    SETTINGS("tab/settings", "设置", Icons.Rounded.Settings, Icons.Outlined.Settings);
}

private object Routes {
    const val PLAYLIST = "playlist/{id}"
    const val ALBUM = "album/{id}"
    const val ARTIST = "artist/{id}"
    const val PLAYLIST_CATEGORY = "playlistCategory/{category}"
    const val DAILY_SONGS = "dailySongs"
    const val NEW_ALBUMS = "newAlbums"
    const val NOW_PLAYING = "nowPlaying"
}

sealed class Destination(val route: String) {
    data object Playlist : Destination(Routes.PLAYLIST)
    data object Album : Destination(Routes.ALBUM)
    data object Artist : Destination(Routes.ARTIST)
    data object PlaylistCategory : Destination(Routes.PLAYLIST_CATEGORY)
    data object DailySongs : Destination(Routes.DAILY_SONGS)
    data object NewAlbums : Destination(Routes.NEW_ALBUMS)
    data object NowPlaying : Destination(Routes.NOW_PLAYING)
}

fun playlistRoute(id: Int) = "playlist/$id"
fun albumRoute(id: Int) = "album/$id"
fun artistRoute(id: Int) = "artist/$id"
fun playlistCategoryRoute(category: String) = "playlistCategory/${category.encodePath()}"
fun dailySongsRoute() = "dailySongs"
fun newAlbumsRoute() = "newAlbums"

private fun String.encodePath(): String =
    java.net.URLEncoder.encode(this, "UTF-8")
