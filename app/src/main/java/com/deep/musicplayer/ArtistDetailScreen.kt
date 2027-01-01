package com.deep.musicplayer

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.deep.musicplayer.data.innertube.ParsedArtistPage
import com.deep.musicplayer.data.innertube.toArtist
import com.deep.musicplayer.ui.applemusic.AppleTrack
import com.deep.musicplayer.ui.applemusic.ArtistScreen
import com.deep.musicplayer.ui.applemusic.ArtistUi
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.CancellationException

@Composable
fun ArtistDetailScreen(
    artist: Artist,
    onBack: () -> Unit,
    onTrackSelected: (List<Track>, Int) -> Unit,
    onAlbumSelected: (Album) -> Unit = {},
    onArtistSelected: (Artist) -> Unit = {}
) {
    val context = LocalContext.current
    val cachedPage = remember(artist.name) { ArtistPageCache.getPage(artist.name) }
    val cachedCatalog = remember(artist.name) { ArtistPageCache.getCatalog(artist.name) }

    var parsedPage by remember(artist.name) { mutableStateOf<ParsedArtistPage?>(cachedPage) }
    var artistCatalog by remember(artist.name) { mutableStateOf(cachedCatalog ?: ArtistCatalog()) }
    var isLoading by remember(artist.name) { mutableStateOf(cachedPage == null && cachedCatalog == null) }

    val isFollowed = FollowedArtistsManager.isFollowed(artist.name)

    LaunchedEffect(artist.name, artist.id) {
        if (cachedPage == null && cachedCatalog == null) {
            isLoading = true
        }

        try {
            val page = MusicRepository.getArtistPageByNameOrId(artist.name, artist.id)
            if (page != null) {
                parsedPage = page
                ArtistPageCache.putPage(artist.name, page)
            }
            isLoading = false

            val catalog = MusicRepository.getArtistCatalog(artist.name)
            if (catalog.topSongs.isNotEmpty() || catalog.albums.isNotEmpty()) {
                artistCatalog = catalog
                ArtistPageCache.putCatalog(artist.name, catalog)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("ArtistDetailScreen", "Error loading artist for ${artist.name}", e)
        } finally {
            isLoading = false
        }
    }

    val page = parsedPage
    val topSongs = page?.topSongs?.ifEmpty { artistCatalog.topSongs } ?: artistCatalog.topSongs
    val albums = page?.albums?.ifEmpty { artistCatalog.albums } ?: artistCatalog.albums
    val singles = page?.singles?.ifEmpty { artistCatalog.singles } ?: artistCatalog.singles
    val featured = page?.featuredPlaylists?.ifEmpty { artistCatalog.featuredOn } ?: artistCatalog.featuredOn
    val similar = page?.similarArtists?.map { it.toArtist() }?.ifEmpty { artistCatalog.similarArtists } ?: artistCatalog.similarArtists

    val knownTrack = topSongs.firstOrNull()?.title

    val artworkRepo = remember { ArtworkRepository.getInstance(context) }
    val artistArtState by rememberArtistArt(artworkRepo, artist.name, knownTrack = knownTrack, fallbackUrl = artist.imageUrl.takeIf { it.isNotBlank() })
    val photoUrl = page?.photoUrl ?: artistArtState?.url ?: artist.imageUrl

    val dominantColors = rememberDominantColors(
        context = context,
        artworkUri = photoUrl,
        defaultColors = DominantColors(primary = Color(0xFF1E293B), accent = Color(0xFF1ED760))
    )

    if (isLoading) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            LyraWaveformLoading(maxHeight = 36.dp)
        }
    } else {
        val libraryTracks = LikedSongsManager.likedTracks.value.filter { it.artist.contains(artist.name, ignoreCase = true) }
        val libraryAlbums = libraryTracks.map { trk ->
            Album(
                id = trk.id,
                title = trk.title,
                artist = trk.artist,
                coverUrl = trk.thumbnailUrl,
                year = "From your library"
            )
        }.distinctBy { it.title }

        val appleTracks = topSongs.map { trk ->
            AppleTrack(
                id = trk.id,
                title = trk.title,
                artist = trk.artist,
                art = trk.thumbnailUrl,
                explicit = false,
                plays = null,
                saved = LikedSongsManager.isLiked(trk)
            )
        }

        val yearRegex = Regex("\\b(19\\d{2}|20\\d{2})\\b")
        val allAlbums = albums
            .distinctBy { it.title.lowercase().trim() }
            .sortedByDescending { album ->
                yearRegex.find(album.year.ifBlank { album.title })?.value?.toIntOrNull() ?: 0
            }

        val allSingles = singles
            .distinctBy { it.title.lowercase().trim() }
            .sortedByDescending { single ->
                yearRegex.find(single.year.ifBlank { single.title })?.value?.toIntOrNull() ?: 0
            }

        val latestReleaseAppleTrack = page?.latestRelease?.let { trk ->
            AppleTrack(
                id = trk.id,
                title = trk.title,
                artist = page.name.ifBlank { artist.name },
                art = trk.thumbnailUrl,
                explicit = false,
                plays = null,
                saved = LikedSongsManager.isLiked(trk)
            )
        }

        val topRecentAlbum = allAlbums.firstOrNull() ?: allSingles.firstOrNull() ?: artistCatalog.recentRelease

        val artistUi = ArtistUi(
            name = page?.name?.ifBlank { artist.name } ?: artist.name,
            monthlyListeners = page?.monthlyListeners ?: "Popular Artist",
            photo = photoUrl,
            avatar = photoUrl,
            seed = dominantColors.primary,
            likedCount = libraryTracks.size,
            following = isFollowed,
            popular = appleTracks,
            latestRelease = latestReleaseAppleTrack,
            recentAlbum = topRecentAlbum,
            albums = allAlbums,
            singles = allSingles,
            fromLibrary = libraryAlbums,
            featuredOn = featured,
            artistPlaylists = artistCatalog.artistPlaylists,
            similarArtists = similar,
            bio = page?.description?.ifBlank { artistCatalog.bio } ?: artistCatalog.bio
        )

        val hazeState = remember { HazeState() }

        ArtistScreen(
            artist = artistUi,
            albums = artistUi.albums,
            nowPlayingId = QueueManager.currentTrack?.id,
            isPlaying = true,
            haze = hazeState,
            accent = dominantColors.accent,
            onBack = onBack,
            onPlayPause = {
                if (topSongs.isNotEmpty()) {
                    onTrackSelected(topSongs, 0)
                }
            },
            onShuffle = {
                if (topSongs.isNotEmpty()) {
                    onTrackSelected(topSongs.shuffled(), 0)
                }
            },
            onToggleFollow = { FollowedArtistsManager.toggleFollow(artist) },
            onTrackClick = { appleTrack ->
                val foundIndex = topSongs.indexOfFirst { it.id == appleTrack.id }
                if (foundIndex != -1) {
                    onTrackSelected(topSongs, foundIndex)
                }
            },
            onAlbumClick = onAlbumSelected,
            onArtistClick = onArtistSelected
        )
    }
}
