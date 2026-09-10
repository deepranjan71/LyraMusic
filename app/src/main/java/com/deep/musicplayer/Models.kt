package com.deep.musicplayer

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String,
    val durationMs: Long = 0L
)

data class Album(
    val id: String,
    val title: String,
    val artist: String,
    val coverUrl: String,
    val year: String = "",
    val tracks: List<Track> = emptyList()
)

data class Artist(
    val id: String,
    val name: String,
    val imageUrl: String
)

data class ArtistCatalog(
    val topSongs: List<Track> = emptyList(),
    val albums: List<Album> = emptyList(),
    val similarArtists: List<Artist> = emptyList(),
    val bio: String = ""
)

data class RichSearchResult(
    val tracks: List<Track> = emptyList(),
    val albums: List<Album> = emptyList(),
    val playlists: List<Album> = emptyList()
)

enum class MusicSource(val displayName: String) {
    JIOSAAVN("JioSaavn"),
    YOUTUBE("YouTube Music"),
    JAMENDO("Jamendo")
}