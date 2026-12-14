package com.deep.musicplayer

import android.widget.Toast
import androidx.activity.compose.BackHandler
import com.deep.musicplayer.ui.components.FrostedTopBar
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.deep.musicplayer.ui.applemusic.FoldState
import com.deep.musicplayer.ui.applemusic.rememberFoldConnection
import com.deep.musicplayer.data.innertube.GenreChip
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import com.deep.musicplayer.data.innertube.InnerTubeShelf
import com.deep.musicplayer.data.innertube.PlaylistTile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class MoodCategory(
    val id: String,
    val title: String,
    val query: String,
    val browseId: String = "",
    val params: String? = null,
    val stripeColor: Color,
    val imageUrl: String
)

/**
 * ExploreTabScreen - Pure InnerTube Inspired Responsive Mood & Genre Explore Page
 * Fetches dynamic InnerTube Genres and curated YouTube Music Playlists.
 * Displays playlist carousels in smooth horizontal scrolling rows.
 */
@Composable
fun ExploreTabScreen(
    onTrackSelected: (List<Track>, Int) -> Unit,
    onAlbumSelected: (Album) -> Unit = {},
    foldState: FoldState? = null,
    hasActiveTrack: Boolean = false
) {
    val context = LocalContext.current
    val foldConnection = foldState?.let {
        rememberFoldConnection(
            fold = it,
            hasActiveTrack = hasActiveTrack,
            thresholdDp = 35f
        )
    }

    var selectedCategory by remember { mutableStateOf<MoodCategory?>(null) }
    var categories by remember { mutableStateOf<List<MoodCategory>>(emptyList()) }
    var isGenresLoading by remember { mutableStateOf(true) }

    val fallbackCategories = remember {
        listOf(
            MoodCategory("trending", "Trending & Viral", "Bollywood Trending Hits", "FEmusic_explore", null, Color(0xFF007AFF), "https://images.unsplash.com/photo-1511671782779-c97d3d27a1d4?w=600"),
            MoodCategory("lofi", "Lo-Fi & Study Focus", "Lo-Fi Beats Study Chill", "FEmusic_explore", null, Color(0xFF9D00FF), "https://images.unsplash.com/photo-1518609878373-06d740f60d8b?w=600"),
            MoodCategory("romance", "Romance & Chill", "Romantic Love Songs 2025", "FEmusic_explore", null, Color(0xFFFA2D48), "https://images.unsplash.com/photo-1516589178581-6cd7833ae3b2?w=600"),
            MoodCategory("workout", "Gym Workout Hype", "High Energy Workout Hits", "FEmusic_explore", null, Color(0xFFFF9500), "https://images.unsplash.com/photo-1534438327276-14e5300c3a48?w=600"),
            MoodCategory("punjabi", "Punjabi Pop & Beats", "Punjabi Party Hits", "FEmusic_explore", null, Color(0xFFFF2D55), "https://images.unsplash.com/photo-1470225620780-dba8ba36b745?w=600"),
            MoodCategory("bollywood", "Bollywood 90s & Retro", "90s 2000s Bollywood Hits", "FEmusic_explore", null, Color(0xFFFFCC00), "https://images.unsplash.com/photo-1514525253161-7a46d19cd819?w=600"),
            MoodCategory("pop", "Pop Chartbusters", "Top Pop Hits 2025", "FEmusic_explore", null, Color(0xFF5856D6), "https://images.unsplash.com/photo-1511379938547-c1f69419868d?w=600"),
            MoodCategory("edm", "EDM & Dance Festival", "EDM Festival Bangers", "FEmusic_explore", null, Color(0xFF5AC8FA), "https://images.unsplash.com/photo-1516450360452-9312f5e86fc7?w=600"),
            MoodCategory("rock", "Rock & Metal Anthems", "Classic Rock Anthems", "FEmusic_explore", null, Color(0xFFFF3B30), "https://images.unsplash.com/photo-1498038432885-c6f3f1b912ee?w=600"),
            MoodCategory("acoustic", "Rainy Day Acoustic", "Acoustic Unplugged Chill", "FEmusic_explore", null, Color(0xFF34C759), "https://images.unsplash.com/photo-1510915361894-db8b60106cb1?w=600"),
            MoodCategory("jazz", "Jazz & Coffee Shop", "Smooth Jazz Coffee Shop", "FEmusic_explore", null, Color(0xFFAF52DE), "https://images.unsplash.com/photo-1511192336575-5a79af67a629?w=600"),
            MoodCategory("gaming", "Gaming & Synthwave", "Gaming Synthwave Cyberpunk", "FEmusic_explore", null, Color(0xFF00E5FF), "https://images.unsplash.com/photo-1550745165-9bc0b252726f?w=600")
        )
    }

    // Fetch Dynamic Genres from InnerTube
    LaunchedEffect(Unit) {
        isGenresLoading = true
        val fetchedChips = withContext(Dispatchers.IO) {
            YouTubeRepository.getExploreGenres()
        }
        if (fetchedChips.isNotEmpty()) {
            val palette = listOf(
                Color(0xFF007AFF), Color(0xFF9D00FF), Color(0xFFFA2D48), Color(0xFFFF9500),
                Color(0xFF34C759), Color(0xFFFFCC00), Color(0xFF5856D6), Color(0xFF5AC8FA),
                Color(0xFFFF3B30), Color(0xFFAF52DE), Color(0xFF00E5FF), Color(0xFFFF2D55)
            )
            val dynamicList = fetchedChips.mapIndexed { idx, chip ->
                val color = parseHexColor(chip.colorHex) ?: palette[idx % palette.size]
                MoodCategory(
                    id = "chip_${chip.browseId}_${idx}",
                    title = chip.title,
                    query = chip.title,
                    browseId = chip.browseId,
                    params = chip.params,
                    stripeColor = color,
                    imageUrl = fallbackCategories.getOrNull(idx % fallbackCategories.size)?.imageUrl ?: "https://images.unsplash.com/photo-1511671782779-c97d3d27a1d4?w=600"
                )
            }
            categories = dynamicList
        } else {
            categories = fallbackCategories
        }
        isGenresLoading = false
    }

    AnimatedContent(
        targetState = selectedCategory,
        transitionSpec = {
            (scaleIn(initialScale = 0.90f) + fadeIn(animationSpec = tween(300))) togetherWith
            (scaleOut(targetScale = 0.95f) + fadeOut(animationSpec = tween(250)))
        },
        label = "explore_transition"
    ) { category ->
        if (category == null) {
            // Main Genre Grid
            BoxWithConstraints(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                val width = this@BoxWithConstraints.maxWidth
                val columns = when {
                    width >= 800.dp -> 4
                    width >= 500.dp -> 3
                    else -> 2
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp)
                        .padding(top = 48.dp, bottom = 100.dp)
                ) {
                    Text(
                        text = "Explore",
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Curated Moods, Genres & YouTube Music Playlists",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 20.dp)
                    )

                    if (isGenresLoading) {
                        Box(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, strokeWidth = 3.dp)
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Loading YouTube Music Genres...",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(columns),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .then(if (foldConnection != null) Modifier.nestedScroll(foldConnection) else Modifier)
                        ) {
                            items(categories, key = { it.id }) { cat ->
                                BitChordMoodCard(
                                    category = cat,
                                    onClick = { selectedCategory = cat }
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Full Page Category Playlists View with Horizontal Scrolling Playlists
            GenrePlaylistsPage(
                category = category,
                onBack = { selectedCategory = null },
                onTrackSelected = onTrackSelected,
                onAlbumSelected = onAlbumSelected,
                foldState = foldState,
                hasActiveTrack = hasActiveTrack
            )
        }
    }
}

/**
 * GenrePlaylistsPage - Full Screen Page displaying InnerTube Curated Playlists in Horizontal Rows
 */
@Composable
private fun GenrePlaylistsPage(
    category: MoodCategory,
    onBack: () -> Unit,
    onTrackSelected: (List<Track>, Int) -> Unit,
    onAlbumSelected: (Album) -> Unit = {},
    foldState: FoldState? = null,
    hasActiveTrack: Boolean = false
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var shelves by remember { mutableStateOf<List<InnerTubeShelf>>(emptyList()) }
    var fallbackPlaylists by remember { mutableStateOf<List<Album>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var selectedLoadingPlaylistId by remember { mutableStateOf<String?>(null) }

    BackHandler { onBack() }

    LaunchedEffect(category.id) {
        isLoading = true
        if (category.browseId.isNotBlank()) {
            val chip = GenreChip(title = category.title, browseId = category.browseId, params = category.params, colorHex = null)
            val fetchedShelves = withContext(Dispatchers.IO) {
                YouTubeRepository.getGenreShelves(chip)
            }
            if (fetchedShelves.isNotEmpty()) {
                shelves = fetchedShelves
            } else {
                fallbackPlaylists = withContext(Dispatchers.IO) {
                    YouTubeRepository.searchPlaylists(category.query)
                }
            }
        } else {
            fallbackPlaylists = withContext(Dispatchers.IO) {
                YouTubeRepository.searchPlaylists(category.query)
            }
        }
        isLoading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 20.dp)
            .padding(bottom = 100.dp)
    ) {
        FrostedTopBar(
            title = category.title,
            scrolled = true,
            onBack = onBack,
            refreshing = isLoading
        )

        Spacer(modifier = Modifier.height(12.dp))

        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = category.stripeColor, strokeWidth = 3.dp)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Fetching ${category.title} Playlists...",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 14.sp
                    )
                }
            }
        } else if (shelves.isEmpty() && fallbackPlaylists.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No playlists found for ${category.title}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 16.sp
                )
            }
        } else if (shelves.isNotEmpty()) {
            val foldConnection = foldState?.let {
                rememberFoldConnection(
                    fold = it,
                    hasActiveTrack = hasActiveTrack,
                    thresholdDp = 35f
                )
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (foldConnection != null) Modifier.nestedScroll(foldConnection) else Modifier),
                verticalArrangement = Arrangement.spacedBy(28.dp)
            ) {
                items(shelves, key = { it.title }) { shelf ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = shelf.title,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )

                        if (shelf.playlists.isNotEmpty()) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(shelf.playlists, key = { it.browseId }) { tile ->
                                    val isPlaylistLoading = selectedLoadingPlaylistId == tile.browseId

                                    TileHorizontalCard(
                                        tile = tile,
                                        isLoading = isPlaylistLoading,
                                        onClick = {
                                            selectedLoadingPlaylistId = tile.browseId
                                            coroutineScope.launch {
                                                try {
                                                    val tracks = withContext(Dispatchers.IO) {
                                                        InnerTubeEngine.getPlaylistTracks(tile.browseId)
                                                    }
                                                    selectedLoadingPlaylistId = null
                                                    if (tracks.isNotEmpty()) {
                                                        val albumObj = Album(
                                                            id = tile.browseId,
                                                            title = tile.title,
                                                            artist = tile.subtitle.ifBlank { "YouTube Music" },
                                                            coverUrl = tile.thumbnailUrl,
                                                            year = "${tracks.size} songs",
                                                            tracks = tracks
                                                        )
                                                        onAlbumSelected(albumObj)
                                                    } else {
                                                        Toast.makeText(context, "Failed to load tracks", Toast.LENGTH_SHORT).show()
                                                    }
                                                } catch (_: Exception) {
                                                    selectedLoadingPlaylistId = null
                                                    Toast.makeText(context, "Error loading playlist", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        } else if (shelf.tracks.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                shelf.tracks.take(5).forEachIndexed { idx, trk ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { onTrackSelected(shelf.tracks, idx) }
                                            .padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AsyncImage(
                                            model = trk.thumbnailUrl,
                                            contentDescription = trk.title,
                                            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)),
                                            contentScale = ContentScale.Crop
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(trk.title, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(trk.artist, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(fallbackPlaylists, key = { it.id }) { pl ->
                    val isPlaylistLoading = selectedLoadingPlaylistId == pl.id

                    PlaylistHorizontalCard(
                        playlist = pl,
                        isLoading = isPlaylistLoading,
                        onClick = {
                            selectedLoadingPlaylistId = pl.id
                            coroutineScope.launch {
                                try {
                                    val details = withContext(Dispatchers.IO) {
                                        YouTubeRepository.getPlaylistDetails(pl.id.removePrefix("yt_pl_"))
                                    }
                                    selectedLoadingPlaylistId = null
                                    if (details != null && details.tracks.isNotEmpty()) {
                                        onAlbumSelected(details)
                                    } else {
                                        Toast.makeText(context, "Failed to load tracks", Toast.LENGTH_SHORT).show()
                                    }
                                } catch (_: Exception) {
                                    selectedLoadingPlaylistId = null
                                    Toast.makeText(context, "Error loading playlist", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

/**
 * Tile Horizontal Card for InnerTube Playlist Tiles
 */
@Composable
private fun TileHorizontalCard(
    tile: PlaylistTile,
    isLoading: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(150.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(4.dp)
    ) {
        Box(
            modifier = Modifier
                .width(142.dp)
                .height(142.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.08f))
        ) {
            AsyncImage(
                model = tile.thumbnailUrl,
                contentDescription = tile.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                }
            } else {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Play",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = tile.title,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Text(
            text = tile.subtitle.ifBlank { "YouTube Music" },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Playlist Horizontal Card for Fallback Search Playlists
 */
@Composable
private fun PlaylistHorizontalCard(
    playlist: Album,
    isLoading: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(150.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(4.dp)
    ) {
        Box(
            modifier = Modifier
                .width(142.dp)
                .height(142.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.08f))
        ) {
            AsyncImage(
                model = playlist.coverUrl,
                contentDescription = playlist.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                }
            } else {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Play",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = playlist.title,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Text(
            text = playlist.artist,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * BitChord Mood/Genre Card Component
 */
@Composable
private fun BitChordMoodCard(
    category: MoodCategory,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(105.dp)
            .shadow(6.dp, RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp))
            .background(category.stripeColor)
            .clickable(onClick = onClick)
    ) {
        // Right Image Area (72% width)
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .fillMaxWidth(0.72f)
                .background(Color.Black.copy(alpha = 0.2f))
        ) {
            AsyncImage(
                model = category.imageUrl,
                contentDescription = category.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Top-Down Gradient Overlay for Text Readability
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to category.stripeColor,
                        0.32f to category.stripeColor.copy(alpha = 0.85f),
                        0.70f to Color.Transparent
                    )
                )
        )

        // Title Text
        Text(
            text = category.title,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp)
                .width(150.dp)
        )
    }
}

private fun parseHexColor(hex: String?): Color? {
    if (hex.isNullOrBlank()) return null
    return try {
        val clean = hex.removePrefix("#")
        val longVal = clean.toLong(16)
        if (clean.length == 8) {
            Color(longVal)
        } else {
            Color(0xFF000000 or longVal)
        }
    } catch (_: Exception) {
        null
    }
}
