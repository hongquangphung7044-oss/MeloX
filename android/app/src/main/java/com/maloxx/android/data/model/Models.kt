package com.maloxx.android.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * Domain and transport models for the NetEase Cloud Music API.
 * Ported from MeloX/Core/Models/MusicModels.swift.
 */

@Serializable
data class Artist(
    @SerialName("id") val id: Int = 0,
    @SerialName("name") val name: String = "未知歌手",
    @SerialName("picUrl") val picURL: String? = null,
    @SerialName("img1v1Url") val avatarURL: String? = null,
    @SerialName("alias") val aliases: List<String> = emptyList()
) {
    val artworkURL: String? get() = makeArtworkURL(picURL ?: avatarURL)
}

@Serializable
data class Album(
    @SerialName("id") val id: Int = 0,
    @SerialName("name") val name: String = "未知专辑",
    @SerialName("picUrl") val picURL: String? = null,
    @SerialName("artists") val artists: List<Artist> = emptyList(),
    @SerialName("artist") private val singleArtist: Artist? = null,
    @SerialName("publishTime") val publishTime: Double? = null,
    @SerialName("size") val size: Int? = null,
    @SerialName("type") val type: String? = null,
    @SerialName("description") val albumDescription: String? = null
) {
    val resolvedArtists: List<Artist>
        get() = artists.ifEmpty { listOfNotNull(singleArtist) }

    val artworkURL: String? get() = makeArtworkURL(picURL)

    val artistText: String
        get() = resolvedArtists.joinToString(" / ") { it.name }
}

@Serializable
data class Song(
    @SerialName("id") val id: Int = 0,
    @SerialName("name") val name: String = "未知歌曲",
    @SerialName("ar") private val ar: List<Artist>? = null,
    @SerialName("artists") private val artistsField: List<Artist>? = null,
    @SerialName("al") private val al: Album? = null,
    @SerialName("album") private val albumField: Album? = null,
    @SerialName("dt") private val dt: Int? = null,
    @SerialName("duration") private val durationField: Int? = null,
    @SerialName("no") val trackNumber: Int? = null,
    @SerialName("cd") val disc: String? = null,
    @SerialName("fee") val fee: Int? = null
) {
    val artists: List<Artist> get() = ar ?: artistsField ?: emptyList()
    val album: Album? get() = al ?: albumField
    val durationMS: Int get() = dt ?: durationField ?: 0

    val artistText: String
        get() = artists.joinToString(" / ") { it.name }

    val durationText: String
        get() {
            val total = durationMS / 1000
            return "%d:%02d".format(total / 60, total % 60)
        }
}

@Serializable
data class UserSummary(
    @SerialName("userId") val userID: Int = 0,
    @SerialName("nickname") val nickname: String = "网易云音乐"
)

@Serializable
data class AccountProfile(
    @SerialName("userId") val id: Int = 0,
    @SerialName("nickname") val nickname: String = "网易云音乐",
    @SerialName("avatarUrl") val avatarURLString: String? = null
) {
    val artworkURL: String? get() = makeArtworkURL(avatarURLString)
}

@Serializable
data class TrackReference(
    @SerialName("id") val id: Int = 0
)

@Serializable
data class Playlist(
    @SerialName("id") val id: Int = 0,
    @SerialName("name") val name: String = "未知歌单",
    @SerialName("coverImgUrl") private val coverImgUrl: String? = null,
    @SerialName("picUrl") private val picUrl: String? = null,
    @SerialName("description") val playlistDescription: String? = null,
    @SerialName("trackCount") val trackCount: Int = 0,
    @SerialName("playCount") val playCount: Int = 0,
    @SerialName("updateFrequency") val updateFrequency: String? = null,
    @SerialName("copywriter") val copywriter: String? = null,
    @SerialName("creator") val creator: UserSummary? = null,
    @SerialName("tracks") var tracks: List<Song> = emptyList(),
    @SerialName("trackIds") val trackIDs: List<TrackReference> = emptyList(),
    @SerialName("subscribed") val subscribed: Boolean = false
) {
    val coverURLString: String? get() = coverImgUrl ?: picUrl
    val artworkURL: String? get() = makeArtworkURL(coverURLString)
}

enum class LoadingPhase {
    Loading, Loaded, Failed;

    companion object {
        fun failed(message: String): LoadingPhase = Failed
    }
}

/** Normalises NetEase artwork URLs to a stable HTTPS form at a fixed size. */
fun makeArtworkURL(source: String?): String? {
    var raw = source?.trim() ?: ""
    if (raw.isEmpty()) return null
    raw = when {
        raw.startsWith("//") -> "https:$raw"
        !raw.contains("://") -> "https://$raw"
        raw.startsWith("http://") -> "https://" + raw.substringAfter("http://")
        else -> raw
    }
    // Drop the server-side image processing chain and request a fixed size.
    val base = raw.substringBefore('?')
    return "$base?param=1024y1024"
}

/** Surfaces the raw payload when the API replies with an unexpected shape. */
@Serializable
data class RawErrorResponse(
    val code: Int? = null,
    val message: String? = null,
    val msg: String? = null
)
