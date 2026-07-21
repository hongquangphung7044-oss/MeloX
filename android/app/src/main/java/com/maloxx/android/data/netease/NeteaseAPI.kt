package com.maloxx.android.data.netease

import com.maloxx.android.data.model.AccountProfile
import com.maloxx.android.data.model.AccountResponse
import com.maloxx.android.data.model.Album
import com.maloxx.android.data.model.AlbumDetailResponse
import com.maloxx.android.data.model.APIStatusResponse
import com.maloxx.android.data.model.Artist
import com.maloxx.android.data.model.ArtistAlbumsResponse
import com.maloxx.android.data.model.ArtistDetailResponse
import com.maloxx.android.data.model.ArtistToplistResponse
import com.maloxx.android.data.model.DailySongsResponse
import com.maloxx.android.data.model.LikedSongsResponse
import com.maloxx.android.data.model.LyricResponse
import com.maloxx.android.data.model.NewAlbumsResponse
import com.maloxx.android.data.model.PersonalizedResponse
import com.maloxx.android.data.model.PlayHistoryResponse
import com.maloxx.android.data.model.Playlist
import com.maloxx.android.data.model.PlaylistDetailResponse
import com.maloxx.android.data.model.SearchPayload
import com.maloxx.android.data.model.SearchResponse
import com.maloxx.android.data.model.Song
import com.maloxx.android.data.model.SongDetailResponse
import com.maloxx.android.data.model.SongURLResponse
import com.maloxx.android.data.model.TopPlaylistsResponse
import com.maloxx.android.data.model.ToplistsResponse
import com.maloxx.android.data.model.UserPlaylistsResponse
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer

/**
 * High-level NetEase Cloud Music API. Ported from
 * MeloX/Core/Networking/NeteaseAPI.swift. All routes go through EAPI.
 */
class NeteaseAPI internal constructor(
    private val settings: com.maloxx.android.data.settings.AppSettings,
    private val client: NeteaseDirectClient
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
    }

    suspend fun recommendedPlaylists(limit: Int = 10): List<Playlist> =
        client.eapi(
            uri = "/api/personalized/playlist",
            data = mapOf("limit" to limit, "total" to true, "n" to 1_000),
            serializer = PersonalizedResponse.serializer()
        ).result

    suspend fun newAlbums(limit: Int = 10, area: String? = null): List<Album> =
        client.eapi(
            uri = "/api/album/new",
            data = mapOf(
                "limit" to limit,
                "offset" to 0,
                "total" to true,
                "area" to (area ?: settings.musicArea)
            ),
            serializer = NewAlbumsResponse.serializer()
        ).albums

    suspend fun toplists(): List<Playlist> =
        client.eapi("/api/toplist", serializer = ToplistsResponse.serializer()).list

    suspend fun topArtists(): List<Artist> =
        client.eapi("/api/toplist/artist", serializer = ArtistToplistResponse.serializer())
            .list
            .artists

    suspend fun playlists(category: String, offset: Int = 0, limit: Int = 50): List<Playlist> =
        when (category) {
            "推荐歌单" -> recommendedPlaylists(limit)
            "排行榜" -> toplists()
            "精品歌单" -> client.eapi(
                uri = "/api/playlist/highquality/list",
                data = mapOf("cat" to "全部", "limit" to limit, "lasttime" to 0, "total" to true),
                serializer = TopPlaylistsResponse.serializer()
            ).playlists
            else -> client.eapi(
                uri = "/api/playlist/list",
                data = mapOf(
                    "cat" to category,
                    "order" to "hot",
                    "offset" to offset,
                    "limit" to limit,
                    "total" to true
                ),
                serializer = TopPlaylistsResponse.serializer()
            ).playlists
        }

    suspend fun playlist(id: Int): Playlist {
        var playlist = client.eapi(
            uri = "/api/v6/playlist/detail",
            data = mapOf("id" to id, "n" to 100_000, "s" to 8),
            serializer = PlaylistDetailResponse.serializer()
        ).playlist

        if (playlist.trackIDs.isEmpty() ||
            playlist.tracks.size >= playlist.trackIDs.size
        ) {
            return playlist
        }

        val detailsByID = playlist.tracks.associateBy { it.id }.toMutableMap()
        val missingIDs = playlist.trackIDs.map { it.id }.filter { detailsByID[it] == null }
        for (chunk in missingIDs.chunked(100)) {
            songDetails(chunk).forEach { detailsByID[it.id] = it }
        }
        playlist = playlist.copy(
            tracks = playlist.trackIDs.mapNotNull { detailsByID[it.id] }
        )
        return playlist
    }

    suspend fun album(id: Int): Pair<Album, List<Song>> {
        val response = client.eapi(
            "/api/v1/album/$id",
            serializer = AlbumDetailResponse.serializer()
        )
        return response.album to response.songs
    }

    suspend fun artist(id: Int): Triple<Artist, List<Song>, List<Album>> {
        val detail = client.eapi(
            "/api/v1/artist/$id",
            serializer = ArtistDetailResponse.serializer()
        )
        val albums = client.eapi(
            uri = "/api/artist/albums/$id",
            data = mapOf("limit" to 100, "offset" to 0, "total" to true),
            serializer = ArtistAlbumsResponse.serializer()
        ).hotAlbums
        return Triple(detail.artist, detail.hotSongs, albums)
    }

    suspend fun songDetails(ids: List<Int>): List<Song> {
        if (ids.isEmpty()) return emptyList()
        val songsArray = ids.map { mapOf("id" to it) }
        val songsJson = sortedJson(songsArray)
        val response = client.eapi(
            uri = "/api/v3/song/detail",
            data = mapOf("c" to songsJson),
            serializer = SongDetailResponse.serializer()
        )
        return response.songs
    }

    suspend fun playbackSource(id: Int): PlaybackSource {
        val bitrate = settings.quality.bitrate.toIntOrNull() ?: 320_000
        val response = try {
            client.eapi(
                uri = "/api/song/enhance/player/url",
                data = mapOf("ids" to "[\"$id\"]", "br" to bitrate),
                serializer = SongURLResponse.serializer()
            )
        } catch (e: Exception) {
            // YesPlayMusic fallback: use the official outer URL when not logged in.
            if (settings.cookie.trim().isEmpty()) {
                return PlaybackSource(
                    url = "https://music.163.com/song/media/outer/url?id=$id",
                    bitrate = null,
                    format = "mp3"
                )
            }
            throw e
        }
        val source = response.data.firstOrNull { it.id == id }
            ?: throw APIException.NoPlayableSource
        if (source.freeTrialInfo != null) throw APIException.TrialSourceOnly
        val raw = source.url ?: throw APIException.NoPlayableSource
        return PlaybackSource(
            url = securePlaybackURL(raw),
            bitrate = source.bitrate,
            format = source.format
        )
    }

    suspend fun songURL(id: Int): String = playbackSource(id).url

    suspend fun search(
        keywords: String,
        kind: SearchKind,
        limit: Int = 30
    ): SearchPayload {
        val response = client.eapi(
            uri = "/api/search/get",
            data = mapOf(
                "s" to keywords,
                "type" to kind.rawValue,
                "limit" to limit,
                "offset" to 0
            ),
            serializer = SearchResponse.serializer()
        )
        return response.result ?: SearchPayload(null, null, null, null)
    }

    suspend fun dailySongs(): List<Song> =
        client.eapi("/api/v3/discovery/recommend/songs", serializer = DailySongsResponse.serializer())
            .data
            .dailySongs

    suspend fun lyrics(id: Int): List<com.maloxx.android.data.lyrics.LyricLine> {
        val response = try {
            client.eapi(
                uri = "/api/song/lyric/v1",
                data = mapOf(
                    "id" to id, "cp" to false, "tv" to 0, "lv" to 0, "rv" to 0,
                    "kv" to 0, "yv" to 0, "ytv" to 0, "yrv" to 0
                ),
                serializer = LyricResponse.serializer()
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            val fallback = client.eapi(
                uri = "/api/song/lyric",
                data = mapOf("id" to id, "tv" to -1, "lv" to -1, "rv" to -1, "kv" to -1, "_nmclfl" to 1),
                serializer = LyricResponse.serializer()
            )
            return com.maloxx.android.data.lyrics.LyricParser.parse(
                yrc = "",
                lrc = fallback.lrc?.lyric ?: "",
                translatedYRC = "",
                translatedLRC = fallback.tlyric?.lyric ?: ""
            )
        }
        return com.maloxx.android.data.lyrics.LyricParser.parse(
            yrc = response.yrc?.lyric ?: "",
            lrc = response.lrc?.lyric ?: "",
            translatedYRC = response.ytlrc?.lyric ?: "",
            translatedLRC = response.tlyric?.lyric ?: ""
        )
    }

    suspend fun accountProfile(): AccountProfile {
        val response = try {
            client.eapi(
                "/api/w/nuser/account/get",
                authenticated = true,
                serializer = AccountResponse.serializer()
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            client.eapi(
                "/api/nuser/account/get",
                authenticated = true,
                serializer = AccountResponse.serializer()
            )
        }
        if (response.code != 200) throw APIException.NotLoggedIn
        return response.profile ?: throw APIException.NotLoggedIn
    }

    suspend fun likedSongs(userID: Int, likedPlaylistID: Int? = null): List<Song> {
        if (likedPlaylistID != null) {
            try {
                val liked = playlist(likedPlaylistID)
                if (liked.tracks.isNotEmpty() || liked.trackCount == 0) {
                    return liked.tracks
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // fall through to the likelist route
            }
        }

        val response = client.eapi(
            uri = "/api/song/like/get",
            data = mapOf("uid" to userID),
            authenticated = true,
            serializer = LikedSongsResponse.serializer()
        )
        validate(response.code)

        val songs = mutableListOf<Song>()
        for (chunk in response.ids.chunked(100)) {
            songs += songDetails(chunk)
        }
        val positions = response.ids.withIndex().associate { it.value to it.index }
        return songs.sortedBy { positions[it.id] ?: Int.MAX_VALUE }
    }

    suspend fun userPlaylists(userID: Int, limit: Int = 2_000): List<Playlist> {
        val response = client.eapi(
            uri = "/api/user/playlist",
            data = mapOf(
                "uid" to userID,
                "limit" to limit,
                "offset" to 0,
                "includeVideo" to true
            ),
            authenticated = true,
            serializer = UserPlaylistsResponse.serializer()
        )
        validate(response.code)
        return response.playlist
    }

    suspend fun recentSongs(userID: Int): List<Song> {
        val response = client.eapi(
            uri = "/api/v1/play/record",
            data = mapOf("uid" to userID, "type" to 1),
            authenticated = true,
            serializer = PlayHistoryResponse.serializer()
        )
        validate(response.code)
        return response.weekData?.map { it.song } ?: emptyList()
    }

    suspend fun setSongLiked(id: Int, isLiked: Boolean) {
        val response = client.eapi(
            uri = "/api/radio/like",
            data = mapOf(
                "alg" to "itembased",
                "trackId" to id,
                "like" to isLiked,
                "time" to "3"
            ),
            authenticated = true,
            serializer = APIStatusResponse.serializer()
        )
        validate(response.code, response.message)
    }

    suspend fun setPlaylistSubscribed(id: Int, isSubscribed: Boolean) {
        val data: MutableMap<String, Any?> = LinkedHashMap()
        data["id"] = id
        if (isSubscribed) data["checkToken"] = NeteaseDirectClient.CHECK_TOKEN
        val path = if (isSubscribed) "/api/playlist/subscribe" else "/api/playlist/unsubscribe"
        val response = client.eapi(
            uri = path,
            data = data,
            requiresCheckToken = true,
            authenticated = true,
            serializer = APIStatusResponse.serializer()
        )
        validate(response.code, response.message)
    }

    suspend fun addSong(id: Int, toPlaylistID: Int) {
        var response = client.eapi(
            uri = "/api/playlist/manipulate/tracks",
            data = mapOf(
                "op" to "add",
                "pid" to toPlaylistID,
                "trackIds" to "[\"$id\"]",
                "imme" to "true"
            ),
            authenticated = true,
            serializer = APIStatusResponse.serializer()
        )
        if (response.code == 512) {
            response = client.eapi(
                uri = "/api/playlist/manipulate/tracks",
                data = mapOf(
                    "op" to "add",
                    "pid" to toPlaylistID,
                    "trackIds" to "[\"$id\",\"$id\"]",
                    "imme" to "true"
                ),
                authenticated = true,
                serializer = APIStatusResponse.serializer()
            )
        }
        validate(response.code, response.message)
    }

    private fun validate(code: Int, message: String? = null) {
        if (code !in 200..299) {
            throw APIException.Server(code, message ?: "网易云音乐未完成操作。")
        }
    }

    private fun securePlaybackURL(source: String): String {
        return if (source.startsWith("http://")) {
            "https://" + source.substringAfter("http://")
        } else source
    }
}

enum class SearchKind(val rawValue: Int, val title: String) {
    SONGS(1, "歌曲"),
    ALBUMS(10, "专辑"),
    ARTISTS(100, "歌手"),
    PLAYLISTS(1_000, "歌单");
}

data class PlaybackSource(
    val url: String,
    val bitrate: Int?,
    val format: String?
)
