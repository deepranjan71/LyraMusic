package com.deep.musicplayer

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.deep.musicplayer.data.innertube.GenreChip
import com.deep.musicplayer.data.innertube.HomeCache
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import com.deep.musicplayer.data.innertube.InnerTubeShelf
import com.deep.musicplayer.ui.applemusic.FoldState
import com.deep.musicplayer.ui.applemusic.GlassCard
import com.deep.musicplayer.ui.applemusic.GlassPill
import com.deep.musicplayer.ui.applemusic.GlassTier
import com.deep.musicplayer.ui.applemusic.LocalAppGlassAccent
import com.deep.musicplayer.ui.applemusic.appGlass
import com.deep.musicplayer.ui.applemusic.bouncyClick
import com.deep.musicplayer.ui.components.statusBarDissolve
import com.deep.musicplayer.ui.theme.SquircleShape
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Year

data class MoodCategory(
    val id: String,
    val title: String,
    val query: String,
    val browseId: String = "",
    val params: String? = null,
    val stripeColor: Color,
    val imageUrl: String,
    val sectionName: String = "Explore"
)

/**
 * ExploreTabScreen - Liquid Glass Moods, Genres & Curated Playlists Explorer
 * Edge-to-edge 120Hz grid with live sibling-glass top chrome, section filters,
 * ambient-tinted genre pages, and grouped inset track cards.
 */
@Composable
fun ExploreTabScreen(
    onTrackSelected: (List<Track>, Int) -> Unit,
    onAlbumSelected: (Album) -> Unit = {},
    foldState: FoldState? = null,
    hasActiveTrack: Boolean = false
) {
    val currentYear = remember { runCatching { Year.now().value }.getOrDefault(2026) }
    var selectedCategory by remember { mutableStateOf<MoodCategory?>(null) }
    var categories by remember { mutableStateOf<List<MoodCategory>>(emptyList()) }
    var sectionNames by remember { mutableStateOf<List<String>>(listOf("All")) }
    var selectedSection by remember { mutableStateOf("All") }
    var isGenresLoading by remember { mutableStateOf(true) }

    val fallbackCategories = remember(currentYear) {
        listOf(
            MoodCategory("trending", "Trending & Viral", "Bollywood Trending Hits $currentYear", "FEmusic_explore", null, Color(0xFF0A84FF), "https://images.unsplash.com/photo-1511671782779-c97d3d27a1d4?w=600", "Moods & moments"),
            MoodCategory("lofi", "Lo-Fi & Study Focus", "Lo-Fi Beats Study Chill", "FEmusic_explore", null, Color(0xFFBF5AF2), "https://images.unsplash.com/photo-1518609878373-06d740f60d8b?w=600", "Moods & moments"),
            MoodCategory("romance", "Romance & Chill", "Romantic Love Songs $currentYear", "FEmusic_explore", null, Color(0xFFFA2D48), "https://images.unsplash.com/photo-1516589178581-6cd7833ae3b2?w=600", "Moods & moments"),
            MoodCategory("workout", "Gym Workout Hype", "High Energy Workout Hits $currentYear", "FEmusic_explore", null, Color(0xFFFF9F0A), "https://images.unsplash.com/photo-1534438327276-14e5300c3a48?w=600", "Moods & moments"),
            MoodCategory("punjabi", "Punjabi Pop & Beats", "Punjabi Party Hits $currentYear", "FEmusic_explore", null, Color(0xFFFF375F), "https://images.unsplash.com/photo-1470225620780-dba8ba36b745?w=600", "Genres"),
            MoodCategory("bollywood", "Bollywood 90s & Retro", "90s 2000s Bollywood Hits", "FEmusic_explore", null, Color(0xFFFFD60A), "https://images.unsplash.com/photo-1514525253161-7a46d19cd819?w=600", "Genres"),
            MoodCategory("pop", "Pop Chartbusters", "Top Pop Hits $currentYear", "FEmusic_explore", null, Color(0xFF5E5CE6), "https://images.unsplash.com/photo-1511379938547-c1f69419868d?w=600", "Genres"),
            MoodCategory("edm", "EDM & Dance Festival", "EDM Festival Bangers $currentYear", "FEmusic_explore", null, Color(0xFF64D2FF), "https://images.unsplash.com/photo-1516450360452-9312f5e86fc7?w=600", "Genres"),
            MoodCategory("rock", "Rock & Metal Anthems", "Classic Rock Anthems", "FEmusic_explore", null, Color(0xFFFF453A), "https://images.unsplash.com/photo-1498038432885-c6f3f1b912ee?w=600", "Genres"),
            MoodCategory("acoustic", "Rainy Day Acoustic", "Acoustic Unplugged Chill", "FEmusic_explore", null, Color(0xFF30D158), "https://images.unsplash.com/photo-1510915361894-db8b60106cb1?w=600", "Moods & moments"),
            MoodCategory("jazz", "Jazz & Coffee Shop", "Smooth Jazz Coffee Shop", "FEmusic_explore", null, Color(0xFFAF52DE), "https://images.unsplash.com/photo-1511192336575-5a79af67a629?w=600", "Genres"),
            MoodCategory("gaming", "Gaming & Synthwave", "Gaming Synthwave Cyberpunk", "FEmusic_explore", null, Color(0xFF00E5FF), "https://images.unsplash.com/photo-1550745165-9bc0b252726f?w=600", "Moods & moments")
        )
    }

    LaunchedEffect(Unit) {
        isGenresLoading = true
        val palette = listOf(
            Color(0xFF0A84FF), Color(0xFFBF5AF2), Color(0xFFFA2D48), Color(0xFFFF9F0A),
            Color(0xFF30D158), Color(0xFFFFD60A), Color(0xFF5E5CE6), Color(0xFF64D2FF),
            Color(0xFFFF453A), Color(0xFFAF52DE), Color(0xFF00E5FF), Color(0xFFFF375F)
        )

        val sectioned = withContext(Dispatchers.IO) {
            HomeCache.genreSections.ifEmpty {
                runCatching { InnerTubeEngine.getMoodsAndGenres() }.getOrDefault(emptyMap())
            }
        }

        if (sectioned.isNotEmpty()) {
            var runningIdx = 0
            val dynamicList = mutableListOf<MoodCategory>()
            val names = mutableListOf("All")
            sectioned.forEach { (secTitle, chips) ->
                if (chips.isNotEmpty()) {
                    names.add(secTitle)
                    chips.forEach { chip ->
                        val color = parseHexColor(chip.colorHex) ?: palette[runningIdx % palette.size]
                        dynamicList.add(
                            MoodCategory(
                                id = "chip_${chip.browseId}_${chip.params.orEmpty()}_$runningIdx",
                                title = chip.title,
                                query = chip.title,
                                browseId = chip.browseId,
                                params = chip.params,
                                stripeColor = color,
                                imageUrl = fallbackCategories[runningIdx % fallbackCategories.size].imageUrl,
                                sectionName = secTitle
                            )
                        )
                        runningIdx++
                    }
                }
            }
            categories = dynamicList.distinctBy { it.title.lowercase() to it.sectionName }
            sectionNames = names.distinct()
        } else {
            val fetchedChips = withContext(Dispatchers.IO) {
                runCatching { YouTubeRepository.getExploreGenres() }.getOrDefault(emptyList())
            }
            if (fetchedChips.isNotEmpty()) {
                categories = fetchedChips.mapIndexed { idx, chip ->
                    MoodCategory(
                        id = "chip_${chip.browseId}_$idx",
                        title = chip.title,
                        query = chip.title,
                        browseId = chip.browseId,
                        params = chip.params,
                        stripeColor = parseHexColor(chip.colorHex) ?: palette[idx % palette.size],
                        imageUrl = fallbackCategories[idx % fallbackCategories.size].imageUrl,
                        sectionName = "Genres"
                    )
                }
                sectionNames = listOf("All")
            } else {
                categories = fallbackCategories
                sectionNames = listOf("All", "Moods & moments", "Genres")
            }
        }
        isGenresLoading = false
    }

    val visibleCategories = remember(categories, selectedSection) {
        if (selectedSection == "All") categories
        else categories.filter { it.sectionName.equals(selectedSection, ignoreCase = true) }
    }

    AnimatedContent(
        targetState = selectedCategory,
        transitionSpec = {
            (scaleIn(initialScale = 0.94f, animationSpec = tween(260)) + fadeIn(animationSpec = tween(240))) togetherWith
                (scaleOut(targetScale = 0.97f, animationSpec = tween(200)) + fadeOut(animationSpec = tween(180)))
        },
        label = "explore_transition"
    ) { category ->
        if (category == null) {
            ExploreGridPage(
                categories = visibleCategories,
                sectionNames = sectionNames,
                selectedSection = selectedSection,
                isLoading = isGenresLoading,
                onSelectSection = { selectedSection = it },
                onCategoryClick = { selectedCategory = it },
                onSurpriseMe = {
                    val pick = visibleCategories.ifEmpty { categories }.randomOrNull()
                    if (pick != null) selectedCategory = pick
                }
            )
        } else {
            GenrePlaylistsPage(
                category = category,
                onBack = { selectedCategory = null },
                onTrackSelected = onTrackSelected,
                onAlbumSelected = onAlbumSelected
            )
        }
    }
}

@Composable
private fun ExploreGridPage(
    categories: List<MoodCategory>,
    sectionNames: List<String>,
    selectedSection: String,
    isLoading: Boolean,
    onSelectSection: (String) -> Unit,
    onCategoryClick: (MoodCategory) -> Unit,
    onSurpriseMe: () -> Unit,
) {
    val gridState = rememberLazyGridState()
    val isScrolled by remember {
        derivedStateOf {
            gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 24
        }
    }
    val exploreHaze = remember { HazeState() }
    val accent = LocalAppGlassAccent.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val hasFilters = sectionNames.size > 1
    val headerClearance = statusTop + if (hasFilters) 128.dp else 88.dp

    val rootBg = if (SettingsManager.isLiquidGlassPlayer) {
        Color.Transparent
    } else if (SettingsManager.isPureAmoledMode) {
        Color.Black
    } else {
        MaterialTheme.colorScheme.background
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(rootBg)
    ) {
        val width = this@BoxWithConstraints.maxWidth
        val columns = when {
            width >= 800.dp -> 4
            width >= 500.dp -> 3
            else -> 2
        }

        // ---------- 1. SCROLLABLE HAZE SOURCE ----------
        Box(
            modifier = Modifier
                .fillMaxSize()
                .haze(exploreHaze) // Swap to .hazeSource(exploreHaze) if upgraded to Haze 2.2
        ) {
            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = headerClearance, bottom = 140.dp),
                    contentAlignment = Alignment.Center
                ) {
                    GlassCard(
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 22.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            LyraWaveformLoading(maxHeight = 32.dp)
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "Loading Moods & Genres...",
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(columns),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(
                        start = 18.dp,
                        end = 18.dp,
                        top = headerClearance,
                        bottom = 172.dp // Scrolls seamlessly beneath floating glass dock
                    ),
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarDissolve(enabled = isScrolled)
                ) {
                    items(categories, key = { it.id }) { cat ->
                        GlassMoodCard(
                            category = cat,
                            onClick = { onCategoryClick(cat) }
                        )
                    }
                }
            }
        }

        // ---------- 2. FLOATING LIVE-GLASS HEADER (Sibling OUTSIDE .haze(exploreHaze)) ----------
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AnimatedVisibility(
                visible = !isScrolled,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Explore",
                            fontSize = 32.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.5).sp,
                            color = Color.White
                        )
                        Text(
                            text = "Moods, genres & curated mixes",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.58f)
                        )
                    }

                    // Surprise Me Glass Pill
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .appGlass(
                                shape = CircleShape,
                                tier = GlassTier.CHROME,
                                haze = exploreHaze,
                                sampleBackdrop = true
                            )
                            .bouncyClick(onSurpriseMe)
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = "Surprise me",
                            tint = accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Surprise",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (hasFilters) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    items(sectionNames, key = { it }) { section ->
                        val active = section == selectedSection
                        GlassPill(
                            selected = active,
                            haze = exploreHaze,
                            sampleBackdrop = true,
                            onClick = { onSelectSection(section) },
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = section,
                                color = if (active) Color.White else Color.White.copy(alpha = 0.80f),
                                fontSize = 13.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * GenrePlaylistsPage - Ambient-Tinted Liquid Glass Category Detail Screen
 */
@Composable
private fun GenrePlaylistsPage(
    category: MoodCategory,
    onBack: () -> Unit,
    onTrackSelected: (List<Track>, Int) -> Unit,
    onAlbumSelected: (Album) -> Unit = {},
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var shelves by remember { mutableStateOf<List<InnerTubeShelf>>(emptyList()) }
    var fallbackPlaylists by remember { mutableStateOf<List<Album>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var selectedLoadingPlaylistId by remember { mutableStateOf<String?>(null) }
    var selectedOptionTrack by remember { mutableStateOf<Track?>(null) }

    BackHandler { onBack() }

    LaunchedEffect(category.id, refreshTrigger) {
        isLoading = true
        shelves = emptyList()
        fallbackPlaylists = emptyList()
        if (category.browseId.isNotBlank() && category.browseId != "FEmusic_explore") {
            val chip = GenreChip(
                title = category.title,
                browseId = category.browseId,
                params = category.params,
                colorHex = null
            )
            val fetchedShelves = withContext(Dispatchers.IO) {
                runCatching { YouTubeRepository.getGenreShelves(chip) }.getOrDefault(emptyList())
            }
            if (fetchedShelves.isNotEmpty()) {
                shelves = fetchedShelves
            } else {
                fallbackPlaylists = withContext(Dispatchers.IO) {
                    runCatching { YouTubeRepository.searchPlaylists(category.query) }.getOrDefault(emptyList())
                }
            }
        } else {
            fallbackPlaylists = withContext(Dispatchers.IO) {
                runCatching { YouTubeRepository.searchPlaylists(category.query) }.getOrDefault(emptyList())
            }
        }
        isLoading = false
    }

    val listState = rememberLazyListState()
    val isScrolled by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 20
        }
    }
    val genreHaze = remember { HazeState() }
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val headerClearance = statusTop + 76.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // ---------- 1. AMBIENT GENRE GLOW + SCROLLABLE HAZE SOURCE ----------
        Box(
            modifier = Modifier
                .fillMaxSize()
                .haze(genreHaze) // Swap to .hazeSource(genreHaze) if upgraded to Haze 2.2
        ) {
            // Top color aura from the selected mood/genre dissolving cleanly into #000000 AMOLED black
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .background(
                        Brush.verticalGradient(
                            0.00f to category.stripeColor.copy(alpha = 0.36f),
                            0.55f to category.stripeColor.copy(alpha = 0.12f),
                            1.00f to Color.Transparent
                        )
                    )
            )

            when {
                isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = headerClearance, bottom = 140.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        GlassCard(
                            shape = RoundedCornerShape(24.dp),
                            contentPadding = PaddingValues(horizontal = 28.dp, vertical = 22.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(
                                    color = category.stripeColor,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(30.dp)
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = "Fetching ${category.title}...",
                                    color = Color.White.copy(alpha = 0.80f),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                shelves.isEmpty() && fallbackPlaylists.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = headerClearance, bottom = 140.dp, start = 24.dp, end = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        GlassCard(
                            shape = RoundedCornerShape(24.dp),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp)
                        ) {
                            Text(
                                text = "No playlists found for ${category.title}",
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                shelves.isNotEmpty() -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarDissolve(enabled = isScrolled),
                        contentPadding = PaddingValues(top = headerClearance, bottom = 172.dp),
                        verticalArrangement = Arrangement.spacedBy(26.dp)
                    ) {
                        items(shelves, key = { it.title }) { shelf ->
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = shelf.title,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))

                                if (shelf.playlists.isNotEmpty()) {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 20.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        items(shelf.playlists, key = { it.browseId }) { tile ->
                                            val isPlaylistLoading = selectedLoadingPlaylistId == tile.browseId
                                            GlassExplorePlaylistCard(
                                                title = tile.title,
                                                subtitle = tile.subtitle.ifBlank { "YouTube Music" },
                                                imageUrl = tile.thumbnailUrl,
                                                isLoading = isPlaylistLoading,
                                                onClick = {
                                                    if (selectedLoadingPlaylistId != null) return@GlassExplorePlaylistCard
                                                    selectedLoadingPlaylistId = tile.browseId
                                                    coroutineScope.launch {
                                                        try {
                                                            val tracks = withContext(Dispatchers.IO) {
                                                                InnerTubeEngine.getPlaylistTracks(tile.browseId)
                                                            }
                                                            selectedLoadingPlaylistId = null
                                                            if (tracks.isNotEmpty()) {
                                                                onAlbumSelected(
                                                                    Album(
                                                                        id = tile.browseId,
                                                                        title = tile.title,
                                                                        artist = tile.subtitle.ifBlank { "YouTube Music" },
                                                                        coverUrl = tile.thumbnailUrl,
                                                                        year = "${tracks.size} songs",
                                                                        tracks = tracks
                                                                    )
                                                                )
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
                                    GlassCard(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 20.dp),
                                        shape = RoundedCornerShape(22.dp),
                                        contentPadding = PaddingValues(vertical = 4.dp)
                                    ) {
                                        shelf.tracks.take(8).forEachIndexed { idx, trk ->
                                            if (idx > 0) {
                                                HorizontalDivider(
                                                    modifier = Modifier.padding(start = 74.dp, end = 14.dp),
                                                    thickness = 0.5.dp,
                                                    color = Color.White.copy(alpha = 0.08f)
                                                )
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { onTrackSelected(shelf.tracks, idx) }
                                                    .padding(start = 12.dp, end = 4.dp, top = 9.dp, bottom = 9.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                AsyncImage(
                                                    model = trk.thumbnailUrl,
                                                    contentDescription = trk.title,
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .border(0.5.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                                                        .background(Color.White.copy(alpha = 0.08f)),
                                                    contentScale = ContentScale.Crop
                                                )
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = trk.title,
                                                        color = Color.White,
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = 15.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                    Text(
                                                        text = trk.artist,
                                                        color = Color.White.copy(alpha = 0.62f),
                                                        fontSize = 12.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                IconButton(onClick = { selectedOptionTrack = trk }) {
                                                    Icon(
                                                        imageVector = Icons.Default.MoreVert,
                                                        contentDescription = "Options",
                                                        tint = Color.White.copy(alpha = 0.60f),
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    // Fallback search results rendered as a crisp 2-column Glass Grid
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarDissolve(enabled = isScrolled),
                        contentPadding = PaddingValues(
                            start = 18.dp,
                            end = 18.dp,
                            top = headerClearance,
                            bottom = 172.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(fallbackPlaylists.chunked(2), key = { row -> row.joinToString("_") { it.id } }) { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                pair.forEach { pl ->
                                    val isPlaylistLoading = selectedLoadingPlaylistId == pl.id
                                    GlassExplorePlaylistCard(
                                        title = pl.title,
                                        subtitle = pl.artist,
                                        imageUrl = pl.coverUrl,
                                        isLoading = isPlaylistLoading,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            if (selectedLoadingPlaylistId != null) return@GlassExplorePlaylistCard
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
                                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // ---------- 2. FLOATING LIVE-GLASS DETAIL TOP BAR (Sibling OUTSIDE .haze(genreHaze)) ----------
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .appGlass(
                        shape = CircleShape,
                        tier = GlassTier.CHROME,
                        haze = genreHaze,
                        sampleBackdrop = true
                    )
                    .bouncyClick(onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .appGlass(
                        shape = CircleShape,
                        tier = GlassTier.CHROME,
                        haze = genreHaze,
                        sampleBackdrop = true
                    )
                    .padding(horizontal = 16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(category.stripeColor)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = category.title,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .size(42.dp)
                    .appGlass(
                        shape = CircleShape,
                        tier = GlassTier.CHROME,
                        haze = genreHaze,
                        sampleBackdrop = true
                    )
                    .bouncyClick { refreshTrigger++ },
                contentAlignment = Alignment.Center
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }

    if (selectedOptionTrack != null) {
        TrackOptionBottomSheet(
            track = selectedOptionTrack,
            onDismiss = { selectedOptionTrack = null }
        )
    }
}

/**
 * Unified Liquid Glass Playlist Card (replaces duplicate TileHorizontalCard & PlaylistHorizontalCard)
 */
@Composable
private fun GlassExplorePlaylistCard(
    title: String,
    subtitle: String,
    imageUrl: String,
    isLoading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .width(154.dp)
            .appGlass(
                shape = RoundedCornerShape(20.dp),
                tier = GlassTier.SUBTLE,
                sampleBackdrop = false
            )
            .bouncyClick(onClick)
            .padding(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(SquircleShape(14.dp))
                .border(0.5.dp, Color.White.copy(alpha = 0.16f), SquircleShape(14.dp))
                .background(Color.White.copy(alpha = 0.08f))
        ) {
            AsyncImage(
                model = imageUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.58f)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(28.dp)
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(34.dp)
                        .appGlass(
                            shape = CircleShape,
                            tier = GlassTier.CHROME,
                            sampleBackdrop = false
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Open",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = title,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtitle.ifBlank { "YouTube Music" },
            color = Color.White.copy(alpha = 0.60f),
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Modern Translucent Liquid Glass Mood / Genre Card
 */
@Composable
private fun GlassMoodCard(
    category: MoodCategory,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(106.dp)
            .appGlass(
                shape = shape,
                tier = GlassTier.SUBTLE,
                sampleBackdrop = false
            )
            .bouncyClick(onClick)
    ) {
        // Subtle right-side artwork bleed
        AsyncImage(
            model = category.imageUrl,
            contentDescription = category.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .fillMaxWidth(0.68f)
                .clip(shape)
        )

        // Luminous tinted glass gradient wash
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .background(
                    Brush.horizontalGradient(
                        0.00f to category.stripeColor.copy(alpha = 0.78f),
                        0.44f to category.stripeColor.copy(alpha = 0.48f),
                        0.82f to Color.Black.copy(alpha = 0.34f),
                        1.00f to Color.Black.copy(alpha = 0.55f)
                    )
                )
        )

        // Crisp glowing accent bar on left + category title
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.90f))
                )
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.68f),
                    modifier = Modifier.size(12.dp)
                )
            }

            Text(
                text = category.title,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 19.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(0.84f)
            )
        }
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
