package com.maloxx.android.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Transport response envelopes. Ported from MeloX/Core/Models/APIResponses.swift. */

@Serializable
data class PersonalizedResponse(
    @SerialName("result") val result: List<Playlist> = emptyList()
)

@Serializable
data class NewAlbumsResponse(
    @SerialName("albums") val albums: List<Album> = emptyList()
)

@Serializable
data class ToplistsResponse(
    @SerialName("list") val list: List<Playlist> = emptyList()
)

@Serializable
data class TopPlaylistsResponse(
    @SerialName("playlists") val playlists: List<Playlist> = emptyList(),
    @SerialName("more") val more: Boolean? = null
)

@Serializable
data class PlaylistDetailResponse(
    @SerialName("playlist") val playlist: Playlist
)

@Serializable
data class SongDetailResponse(
    @SerialName("songs") val songs: List<Song> = emptyList()
)

@Serializable
data class SongURLResponse(
    @SerialName("data") val data: List<SongURL> = emptyList()
)

@Serializable
data class SongURL(
    @SerialName("id") val id: Int = 0,
    @SerialName("url") val url: String? = null,
    @SerialName("br") val bitrate: Int? = null,
    @SerialName("type") val format: String? = null,
    @SerialName("freeTrialInfo") val freeTrialInfo: FreeTrialInfo? = null
)

@Serializable
data class FreeTrialInfo(
    @SerialName("start") val start: Int? = null,
    @SerialName("end") val end: Int? = null
)

@Serializable
data class AlbumDetailResponse(
    @SerialName("album") val album: Album,
    @SerialName("songs") val songs: List<Song> = emptyList()
)

@Serializable
data class ArtistDetailResponse(
    @SerialName("artist") val artist: Artist,
    @SerialName("hotSongs") val hotSongs: List<Song> = emptyList()
)

@Serializable
data class ArtistAlbumsResponse(
    @SerialName("hotAlbums") val hotAlbums: List<Album> = emptyList()
)

@Serializable
data class ArtistToplistResponse(
    @SerialName("list") val list: ArtistToplist = ArtistToplist()
)

@Serializable
data class ArtistToplist(
    @SerialName("artists") val artists: List<Artist> = emptyList()
)

@Serializable
data class SearchResponse(
    @SerialName("result") val result: SearchPayload? = null
)

@Serializable
data class SearchPayload(
    @SerialName("songs") val songs: List<Song>? = null,
    @SerialName("albums") val albums: List<Album>? = null,
    @SerialName("artists") val artists: List<Artist>? = null,
    @SerialName("playlists") val playlists: List<Playlist>? = null
)

@Serializable
data class DailySongsResponse(
    @SerialName("data") val data: DailySongsData = DailySongsData()
)

@Serializable
data class DailySongsData(
    @SerialName("dailySongs") val dailySongs: List<Song> = emptyList()
)

@Serializable
data class LyricResponse(
    @SerialName("lrc") val lrc: LyricContent? = null,
    @SerialName("yrc") val yrc: LyricContent? = null,
    @SerialName("tlyric") val tlyric: LyricContent? = null,
    @SerialName("ytlrc") val ytlrc: LyricContent? = null
)

@Serializable
data class LyricContent(
    @SerialName("lyric") val lyric: String? = null
)

@Serializable
data class AccountResponse(
    @SerialName("code") val code: Int = 0,
    @SerialName("profile") val profile: AccountProfile? = null
)

@Serializable
data class LikedSongsResponse(
    @SerialName("code") val code: Int = 0,
    @SerialName("ids") val ids: List<Int> = emptyList()
)

@Serializable
data class UserPlaylistsResponse(
    @SerialName("code") val code: Int = 0,
    @SerialName("playlist") val playlist: List<Playlist> = emptyList(),
    @SerialName("more") val more: Boolean? = null
)

@Serializable
data class PlayHistoryResponse(
    @SerialName("code") val code: Int = 0,
    @SerialName("weekData") val weekData: List<PlayHistoryItem>? = null,
    @SerialName("allData") val allData: List<PlayHistoryItem>? = null
)

@Serializable
data class PlayHistoryItem(
    @SerialName("song") val song: Song,
    @SerialName("playCount") val playCount: Int? = null
)

@Serializable
data class APIStatusResponse(
    @SerialName("code") val code: Int = 0,
    @SerialName("message") val message: String? = null
)
