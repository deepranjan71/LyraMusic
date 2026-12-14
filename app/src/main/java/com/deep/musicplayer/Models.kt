package com.deep.musicplayer

import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.google.gson.annotations.SerializedName

@Keep
@Immutable
data class Track(
    @SerializedName("id") val id: String = "",
    @SerializedName("title") val title: String = "",
    @SerializedName("artist") val artist: String = "",
    @SerializedName("thumbnailUrl") val thumbnailUrl: String = "",
    @SerializedName("durationMs") val durationMs: Long = 0L,
    @SerializedName("viewCount") val viewCount: Long = 0L,
    @SerializedName("audioUri") val audioUri: String? = null
)

@Keep
@Immutable
data class Album(
    @SerializedName("id") val id: String = "",
    @SerializedName("title") val title: String = "",
    @SerializedName("artist") val artist: String = "",
    @SerializedName("coverUrl") val coverUrl: String = "",
    @SerializedName("year") val year: String = "",
    @SerializedName("tracks") val tracks: List<Track> = emptyList()
)

@Keep
@Immutable
data class Artist(
    @SerializedName("id") val id: String = "",
    @SerializedName("name") val name: String = "",
    @SerializedName("imageUrl") val imageUrl: String = ""
)

@Keep
@Immutable
data class ArtistCatalog(
    @SerializedName("topSongs") val topSongs: List<Track> = emptyList(),
    @SerializedName("albums") val albums: List<Album> = emptyList(),
    @SerializedName("singles") val singles: List<Album> = emptyList(),
    @SerializedName("featuredOn") val featuredOn: List<Album> = emptyList(),
    @SerializedName("artistPlaylists") val artistPlaylists: List<Album> = emptyList(),
    @SerializedName("similarArtists") val similarArtists: List<Artist> = emptyList(),
    @SerializedName("bio") val bio: String = "",
    @SerializedName("recentRelease") val recentRelease: Album? = null
)

@Keep
@Immutable
data class RichSearchResult(
    @SerializedName("tracks") val tracks: List<Track> = emptyList(),
    @SerializedName("albums") val albums: List<Album> = emptyList(),
    @SerializedName("playlists") val playlists: List<Album> = emptyList(),
    @SerializedName("artists") val artists: List<Artist> = emptyList()
)

enum class MusicSource(val displayName: String) {
    YOUTUBE("YouTube Music"),
    JAMENDO("Jamendo")
}

@Keep
@Immutable
data class HomeItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val art: Any?,
    val seed: Color = Color(0xFF1E293B),
    val circle: Boolean = false,
)

enum class ShelfStyle {
    Cards, Songs, Artists, Videos
}

@Keep
@Immutable
data class HomeShelf(
    val id: String,
    val title: String,
    val style: ShelfStyle = ShelfStyle.Cards,
    val items: List<HomeItem>,
)
