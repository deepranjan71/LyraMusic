package com.deep.musicplayer.data.innertube

import androidx.annotation.Keep
import com.deep.musicplayer.Album
import com.deep.musicplayer.Artist
import com.deep.musicplayer.Track

@Keep
data class Song(
    val videoId: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String?
)

@Keep
data class Shelf(
    val title: String,
    val songs: List<Song>
)

@Keep
data class ArtistResult(
    val browseId: String,
    val name: String,
    val thumbnailUrl: String?
)

@Keep
data class ParsedArtistPage(
    val name: String,
    val description: String,
    val photoUrl: String?,
    val monthlyListeners: String?,
    val latestRelease: Track?,
    val topSongs: List<Track>,
    val albums: List<Album>,
    val singles: List<Album>,
    val featuredPlaylists: List<Album>,
    val similarArtists: List<ArtistResult>
)

// Adapter Extension Functions
fun Song.toTrack(): Track = Track(
    id = if (videoId.startsWith("yt_")) videoId else "yt_$videoId",
    title = title,
    artist = artist,
    thumbnailUrl = thumbnailUrl.orEmpty()
)

fun Shelf.toAlbum(): Album = Album(
    id = "yt_pl_$title",
    title = title,
    artist = "YouTube Music",
    coverUrl = songs.firstOrNull()?.thumbnailUrl.orEmpty(),
    year = "${songs.size} songs",
    tracks = songs.map { it.toTrack() }
)

fun ArtistResult.toArtist(): Artist = Artist(
    id = browseId,
    name = name,
    imageUrl = thumbnailUrl.orEmpty()
)
