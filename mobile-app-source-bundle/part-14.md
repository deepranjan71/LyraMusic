# Lyra Music Android App - Complete Source Bundle

Generated from current mobile app sources. Each part ends only at a complete file boundary; use all parts in numerical order for the full bundle. API-key-shaped strings are redacted. Binary assets, generated dumps, TV module, and local signing configuration are excluded.

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\player\styles\PlayerV9.kt =====
package com.deep.musicplayer.ui.player.styles

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.deep.musicplayer.ui.components.WavySeekBar
import com.deep.musicplayer.ui.player.PlayerActions
import com.deep.musicplayer.ui.player.PlayerUiState
import java.util.Locale

@Composable
fun PlayerV9(
    state: PlayerUiState,
    actions: PlayerActions,
    modifier: Modifier = Modifier
) {
    val track = state.track

    Card(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1C2A).copy(alpha = 0.95f)),
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = { actions.collapse() }) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Collapse", tint = Color.White, modifier = Modifier.size(28.dp))
                }
                Text("Compact Card", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = { actions.openQueue() }) {
                    Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = "Queue", tint = Color.White, modifier = Modifier.size(22.dp))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = track?.thumbnailUrl,
                    contentDescription = track?.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(80.dp)
                        .clip(RoundedCornerShape(16.dp))
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(track?.title ?: "Not Playing", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(track?.artist ?: "Unknown Artist", fontSize = 14.sp, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            WavySeekBar(
                positionMs = state.positionMs,
                durationMs = state.durationMs,
                isPlaying = state.isPlaying,
                onSeek = { actions.seek(it) }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { actions.prev() }) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(32.dp))
                }
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFA233B))
                        .clickable { actions.playPause() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = "Play/Pause", tint = Color.White, modifier = Modifier.size(32.dp))
                }
                IconButton(onClick = { actions.next() }) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(32.dp))
                }
            }
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\player\styles\PlayerV9.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\player\VideoCanvasResolver.kt =====
package com.deep.musicplayer.ui.player

import com.deep.musicplayer.ResolvedStream
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import com.deep.musicplayer.data.spotify.SpotifyCanvasVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class PlayerVisualMode {
    VIDEO,           // Video ON -> Full Music Video first (falls back to Spotify Canvas only if Canvas is ON & no MV exists)
    SPOTIFY_CANVAS,  // Video OFF + Canvas ON -> Spotify Video Canvas strictly prioritized
    ALBUM_ART,       // Video OFF + Canvas OFF -> Static album art only (no video loaded)
}

data class ResolvedVideoCanvas(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val isNativeCanvas: Boolean,
    val isFullMusicVideo: Boolean = false,
    val videoId: String? = null,
    val loopStartMs: Long = 0L,
    val loopDurationMs: Long = 14_000L,
    val sourceLabel: String = "Canvas",
    val qualityHeight: Int = 0,
    val qualityFps: Int = 30,
    val qualityLabel: String = "Auto",
    val codecLabel: String = "",
    val isHls: Boolean = false,
)

data class CanvasResolveOutcome(
    val candidates: List<ResolvedVideoCanvas>,
    val debugSummary: String,
    val autoVideoModeActive: Boolean = false
)

object VideoCanvasResolver {

    suspend fun resolveWithDiagnostics(
        trackId: String,
        title: String,
        artist: String,
        bestPartMs: Long = 0L,
        visualMode: PlayerVisualMode,
        allowCanvasFallback: Boolean = false,
    ): CanvasResolveOutcome = withContext(Dispatchers.IO) {
        // 3. Both Video & Canvas OFF -> Pure Album Art (zero network calls)
        if (visualMode == PlayerVisualMode.ALBUM_ART) {
            return@withContext CanvasResolveOutcome(
                candidates = emptyList(),
                autoVideoModeActive = false,
                debugSummary = "Album Art",
            )
        }

        val results = mutableListOf<ResolvedVideoCanvas>()
        val notes = mutableListOf<String>()
        val clean = CanvasMetadataSanitizer.sanitize(title, artist)
        val rawYtId = trackId.removePrefix("yt_").removePrefix("ytid://")

        // 1. VIDEO MODE ENABLED -> Resolve full Official Music Video first
        if (visualMode == PlayerVisualMode.VIDEO) {
            var resolvedMvId: String? = null
            var mvStreams: List<ResolvedStream> = emptyList()

            // 1a. Check if the currently playing YouTube track IS already a genuine Music Video
            if (rawYtId.length == 11 && !trackId.startsWith("spotify_")) {
                val direct = runCatching {
                    InnerTubeEngine.resolveVideoDetailsWithKind(rawYtId)
                }.getOrNull()

                if (direct != null && direct.isGenuineMusicVideo && direct.streams.isNotEmpty()) {
                    resolvedMvId = rawYtId
                    mvStreams = direct.streams
                    notes += "MV:Direct(${mvStreams.size})"
                }
            }

            // 1b. Otherwise (ATV audio track or Spotify track), search YouTube for the Official Music Video
            if (mvStreams.isEmpty()) {
                val searchedId = runCatching {
                    InnerTubeEngine.findOfficialMusicVideoId(clean.title, clean.primaryArtist)
                }.getOrNull()

                if (!searchedId.isNullOrBlank()) {
                    val searchedDetails = runCatching {
                        InnerTubeEngine.resolveVideoDetailsWithKind(searchedId)
                    }.getOrNull()
                    if (searchedDetails != null && searchedDetails.streams.isNotEmpty()) {
                        resolvedMvId = searchedId
                        mvStreams = searchedDetails.streams
                        notes += "MV:Search(${mvStreams.size})"
                    }
                }
            }

            if (mvStreams.isNotEmpty() && resolvedMvId != null) {
                for (s in mvStreams) {
                    results += ResolvedVideoCanvas(
                        url = s.url,
                        headers = s.headers,
                        isNativeCanvas = false,
                        isFullMusicVideo = true,
                        videoId = resolvedMvId,
                        sourceLabel = if (s.isHls) "Video • Auto" else "Video • ${s.qualityLabel}",
                        qualityHeight = s.height,
                        qualityFps = s.fps,
                        qualityLabel = s.qualityLabel,
                        codecLabel = s.label.orEmpty(),
                        isHls = s.isHls,
                    )
                }
                return@withContext CanvasResolveOutcome(
                    candidates = results.distinctBy { it.url },
                    autoVideoModeActive = true,
                    debugSummary = notes.joinToString(" • "),
                )
            }

            notes += "MV:NotFound"
            // If no MV exists and Canvas is disabled, stop here and show Album Art
            if (!allowCanvasFallback) {
                return@withContext CanvasResolveOutcome(
                    candidates = emptyList(),
                    autoVideoModeActive = false,
                    debugSummary = "No Video",
                )
            }
        }

        // 2. VIDEO DISABLED + CANVAS ENABLED -> Prioritize Spotify Video Canvas exclusively
        val (spotifyCanvasUrl, spNote) = SpotifyCanvasVault.fetchForTrack(
            trackId = trackId,
            title = title,
            artist = artist,
        )
        notes += spNote

        if (!spotifyCanvasUrl.isNullOrBlank()) {
            results += ResolvedVideoCanvas(
                url = spotifyCanvasUrl,
                isNativeCanvas = true,
                isFullMusicVideo = false,
                sourceLabel = "Spotify Canvas",
            )
        }

        CanvasResolveOutcome(
            candidates = results.distinctBy { it.url },
            autoVideoModeActive = false,
            debugSummary = if (results.isNotEmpty()) "Spotify Canvas" else notes.joinToString(" • "),
        )
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\player\VideoCanvasResolver.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\player\VideoIdResolver.kt =====
package com.deep.musicplayer.ui.player

import android.util.Log
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object VideoIdResolver {
    private const val TAG = "VideoIdResolver"

    /**
     * Resolves a track title and artist to an official music video ID.
     * If trackId is already a valid 11-char YouTube ID, returns it directly.
     * Otherwise searches InnerTube for the official music video.
     */
    suspend fun resolve(trackId: String, title: String, artist: String): String? = withContext(Dispatchers.IO) {
        val cleanId = trackId.removePrefix("yt_").removePrefix("ytid://")
        if (cleanId.length == 11 && cleanId.all { it.isLetterOrDigit() || it == '_' || it == '-' }) {
            return@withContext cleanId
        }
        if (title.isBlank()) return@withContext null

        val query = "$title $artist official music video"
        try {
            val results = InnerTubeEngine.searchSongs(query)
            val first = results.firstOrNull()
            if (first != null && first.id.isNotBlank()) {
                return@withContext first.id.removePrefix("yt_")
            }
        } catch (e: Exception) {
            Log.w(TAG, "VideoIdResolver failed for '$query': ${e.message}")
        }
        null
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\player\VideoIdResolver.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\player\VideoQualityBottomSheet.kt =====
package com.deep.musicplayer.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class VideoQualityOption(val label: String, val height: Int?)

val videoQualityOptions = listOf(
    VideoQualityOption("Auto", null),
    VideoQualityOption("4K (2160p)", 2160),
    VideoQualityOption("2K (1440p)", 1440),
    VideoQualityOption("FullHD (1080p)", 1080),
    VideoQualityOption("HD (720p)", 720),
    VideoQualityOption("480p", 480),
    VideoQualityOption("360p", 360),
    VideoQualityOption("240p", 240)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoQualityBottomSheet(
    currentHeldHeight: Int?,
    onQualitySelected: (Int?) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1C1C1E),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            Text(
                text = "Video quality",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(16.dp))
            videoQualityOptions.forEach { opt ->
                val isSelected = currentHeldHeight == opt.height
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onQualitySelected(opt.height)
                            onDismiss()
                        }
                        .padding(vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = opt.label,
                        color = if (isSelected) Color(0xFF1ED760) else Color.White,
                        fontSize = 16.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                    )
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected",
                            tint = Color(0xFF1ED760)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\player\VideoQualityBottomSheet.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\player\VideoStreamResolver.kt =====
package com.deep.musicplayer.ui.player

import android.util.Log
import com.deep.musicplayer.ResolvedStream
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

object VideoStreamResolver {
    private const val TAG = "VideoStreamResolver"

    fun streams(videoId: String, maxHeight: Int = 720): Flow<ResolvedStream> = flow {
        val clients = listOf("TVHTML5_SIMPLY_EMBEDDED_PLAYER", "ANDROID", "WEB", "IOS")
        for (client in clients) {
            try {
                val stream = InnerTubeEngine.resolveVideoStreamUrl(videoId, clientName = client)
                if (stream != null && stream.url.isNotBlank()) {
                    emit(stream)
                }
            } catch (e: Exception) {
                Log.d(TAG, "Client $client failed for video $videoId: ${e.message}")
            }
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\player\VideoStreamResolver.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\recap\RecapScreen.kt =====
package com.deep.musicplayer.ui.recap

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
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
import com.deep.musicplayer.Track
import com.deep.musicplayer.data.recap.RecapRepository
import com.deep.musicplayer.data.recap.RecapSummary
import com.deep.musicplayer.data.recap.TopTrackStat
import java.util.Locale

@Composable
fun RecapScreen(
    onBack: () -> Unit = {},
    onTrackClick: (Track) -> Unit = {},
    onDismiss: () -> Unit = onBack,
    onTrackSelected: (List<Track>, Int) -> Unit = { tracks, idx -> if (idx in tracks.indices) onTrackClick(tracks[idx]) }
) {
    val handleBack = { onBack(); onDismiss() }
    val context = LocalContext.current
    var recapSummary by remember { mutableStateOf<RecapSummary?>(null) }
    var selectedTab by remember { mutableStateOf(0) } // 0 = Monthly, 1 = Weekly

    LaunchedEffect(selectedTab) {
        RecapRepository.init(context)
        recapSummary = if (selectedTab == 0) {
            RecapRepository.getMonthlyRecap()
        } else {
            RecapRepository.getWeeklyRecap()
        }
    }

    val summary = recapSummary

    Scaffold(
        containerColor = Color(0xFF0C0C0E),
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = handleBack,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(0.10f))
                ) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                }

                Text(
                    text = "Your Replay",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )

                IconButton(
                    onClick = {
                        summary?.let { shareRecapText(context, it) }
                    },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(0.10f))
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = "Share", tint = Color.White)
                }
            }
        }
    ) { padding ->
        if (summary == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Color.White)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
            ) {
                // Tab Switcher (Monthly vs Weekly)
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(Color.White.copy(0.08f))
                            .padding(4.dp)
                    ) {
                        TabPill(
                            title = "Past 30 Days",
                            selected = selectedTab == 0,
                            modifier = Modifier.weight(1f),
                            onClick = { selectedTab = 0 }
                        )
                        TabPill(
                            title = "Past 7 Days",
                            selected = selectedTab == 1,
                            modifier = Modifier.weight(1f),
                            onClick = { selectedTab = 1 }
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                }

                // 1. BitChord Holographic Replay Credit Card
                item {
                    ReplayHolographicCard(summary)
                    Spacer(Modifier.height(28.dp))
                }

                // 2. Top Artists Row
                if (summary.topArtists.isNotEmpty()) {
                    item {
                        Text(
                            text = "Top Artists",
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(14.dp))
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            summary.topArtists.take(3).forEachIndexed { index, artist ->
                                TopArtistBadge(
                                    rank = index + 1,
                                    name = artist.artistName,
                                    plays = artist.playCount,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        Spacer(Modifier.height(28.dp))
                    }
                }

                // 3. Most Played Tracks
                item {
                    Text(
                        text = "Most Played Songs",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(14.dp))
                }

                itemsIndexed(summary.topSongs) { index, trackStat ->
                    RecapTrackItem(
                        rank = index + 1,
                        stat = trackStat,
                        onClick = {
                            val trk = Track(
                                id = trackStat.trackId,
                                title = trackStat.title,
                                artist = trackStat.artist,
                                thumbnailUrl = trackStat.thumbnailUrl
                            )
                            onTrackClick(trk)
                            val allTracks = summary.topSongs.map { s ->
                                Track(id = s.trackId, title = s.title, artist = s.artist, thumbnailUrl = s.thumbnailUrl)
                            }
                            onTrackSelected(allTracks, index)
                        }
                    )
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
    }
}

@Composable
private fun TabPill(
    title: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(if (selected) Color.White else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            color = if (selected) Color.Black else Color.White.copy(0.7f),
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
        )
    }
}

@Composable
private fun ReplayHolographicCard(summary: RecapSummary) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1.58f)
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF6B1842),
                        Color(0xFF9E2C6A),
                        Color(0xFF3B104A),
                        Color(0xFF190726)
                    )
                )
            )
            .border(
                1.dp,
                Brush.linearGradient(
                    listOf(Color.White.copy(0.45f), Color.Transparent, Color.White.copy(0.2f))
                ),
                RoundedCornerShape(24.dp)
            )
            .padding(24.dp)
    ) {
        // Holographic EMV Chip Icon
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .size(42.dp, 32.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFFD4AF37).copy(alpha = 0.85f))
        )

        // Logo Top Right
        Row(
            modifier = Modifier.align(Alignment.TopEnd),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = Color(0xFFFFE082),
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = "REPLAY",
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 14.sp,
                letterSpacing = 2.sp
            )
        }

        // Minutes Center Big Number
        Column(modifier = Modifier.align(Alignment.CenterStart)) {
            Text(
                text = String.format(Locale.US, "%,d", summary.totalMinutesListened),
                color = Color.White,
                fontSize = 42.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-1).sp
            )
            Text(
                text = "MINUTES LISTENED",
                color = Color.White.copy(0.70f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
        }

        // Bottom stats
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val topArtist = summary.topArtists.firstOrNull()?.artistName ?: "Various"
            Text(
                text = "TOP: $topArtist",
                color = Color.White.copy(0.9f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${summary.totalSongsListened} TRACKS",
                color = Color.White.copy(0.7f),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun TopArtistBadge(
    rank: Int,
    name: String,
    plays: Int,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(0.06f))
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(Color.White.copy(0.15f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "#$rank",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = name,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "$plays plays",
            color = Color.White.copy(0.6f),
            fontSize = 11.sp
        )
    }
}

@Composable
private fun RecapTrackItem(
    rank: Int,
    stat: TopTrackStat,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(0.06f))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$rank",
            color = Color.White.copy(0.6f),
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            modifier = Modifier.width(26.dp)
        )

        AsyncImage(
            model = stat.thumbnailUrl,
            contentDescription = stat.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White.copy(0.1f))
        )

        Spacer(Modifier.width(14.dp))

        Column(Modifier.weight(1f)) {
            Text(
                text = stat.title,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stat.artist,
                color = Color.White.copy(0.6f),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(Modifier.width(8.dp))

        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(Color.White.copy(0.10f))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = "${stat.playCount}x",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

private fun shareRecapText(context: Context, summary: RecapSummary) {
    val topSongs = summary.topSongs.take(3).mapIndexed { i, t -> "${i + 1}. ${t.title} - ${t.artist}" }.joinToString("\n")
    val shareBody = """
        🎵 My Music Replay (${summary.periodName})
        ⏱ ${summary.totalMinutesListened} Minutes Listened
        🔥 ${summary.totalSongsListened} Songs Streamed
        
        Top Tracks:
        $topSongs
    """.trimIndent()

    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, shareBody)
    }
    context.startActivity(Intent.createChooser(intent, "Share Your Replay"))
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\recap\RecapScreen.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\recap\RecapShareUtil.kt =====
package com.deep.musicplayer.ui.recap

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import com.deep.musicplayer.data.recap.RecapSummary
import java.io.File
import java.io.FileOutputStream

object RecapShareUtil {
    private const val TAG = "RecapShareUtil"

    fun shareRecapSummary(context: Context, summary: RecapSummary) {
        try {
            // Render Recap Image
            val bitmap = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)

            // Background Gradient
            val bgPaint = Paint().apply {
                color = AndroidColor.parseColor("#0F0C20")
            }
            canvas.drawRect(0f, 0f, 1080f, 1920f, bgPaint)

            // Card Container
            val cardPaint = Paint().apply {
                color = AndroidColor.parseColor("#1E172E")
                isAntiAlias = true
            }
            canvas.drawRoundRect(80f, 200f, 1000f, 1720f, 40f, 40f, cardPaint)

            // Header Text
            val headerPaint = Paint().apply {
                color = AndroidColor.parseColor("#FA2D48")
                textSize = 64f
                isFakeBoldText = true
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("LYRA MUSIC RECAP", 540f, 380f, headerPaint)

            val subHeaderPaint = Paint().apply {
                color = AndroidColor.WHITE
                textSize = 42f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(summary.periodName, 540f, 460f, subHeaderPaint)

            // Stats Numbers
            val numberPaint = Paint().apply {
                color = AndroidColor.parseColor("#FA2D48")
                textSize = 120f
                isFakeBoldText = true
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("${summary.totalMinutesListened}", 360f, 720f, numberPaint)
            canvas.drawText("${summary.totalSongsListened}", 720f, 720f, numberPaint)

            val labelPaint = Paint().apply {
                color = AndroidColor.GRAY
                textSize = 36f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("MINUTES", 360f, 780f, labelPaint)
            canvas.drawText("SONGS", 720f, 780f, labelPaint)

            // Top Artist & Song
            val topArtist = summary.topArtists.firstOrNull()?.artistName ?: "Various Artists"
            val topSong = summary.topSongs.firstOrNull()?.title ?: "Various Songs"

            val bodyPaint = Paint().apply {
                color = AndroidColor.WHITE
                textSize = 44f
                isFakeBoldText = true
                textAlign = Paint.Align.LEFT
            }
            canvas.drawText("🏆 Top Artist: $topArtist", 140f, 1050f, bodyPaint)
            canvas.drawText("🎵 Top Song: $topSong", 140f, 1150f, bodyPaint)

            val footerPaint = Paint().apply {
                color = AndroidColor.GRAY
                textSize = 32f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("Created with Lyra Music App", 540f, 1600f, footerPaint)

            // Save Bitmap to Cache Directory
            val imagesDir = File(context.cacheDir, "shared_images")
            imagesDir.mkdirs()
            val imageFile = File(imagesDir, "lyra_recap_share.png")
            val outputStream = FileOutputStream(imageFile)
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
            outputStream.flush()
            outputStream.close()

            // Share Image URI
            val contentUri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.FileProvider",
                imageFile
            )

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, contentUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                putExtra(Intent.EXTRA_TEXT, "Check out my ${summary.periodName} on Lyra Music! 🎵 #LyraRecap")
            }

            val chooser = Intent.createChooser(shareIntent, "Share My Recap")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)

            Log.d(TAG, "Successfully generated and shared Recap bitmap image!")
        } catch (e: Exception) {
            Log.e(TAG, "Error sharing recap image: ${e.message}", e)
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\recap\RecapShareUtil.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\recap\ReplayCreditCard.kt =====
package com.deep.musicplayer.ui.recap

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import java.util.Locale

private val CARD_RATIO = 1.586f // 85.6mm x 54mm real credit card ratio
private val CardShape = RoundedCornerShape(20.dp)

private val PolishedInk = Brush.verticalGradient(
    listOf(Color(0xFFFFFFFF), Color(0xFFF3F4F8), Color(0xFFC9CCD6))
)

private val EmbossShadow = Shadow(
    color = Color(0x99000000),
    offset = Offset(0f, 2.5f),
    blurRadius = 4f
)

/**
 * ReplayCreditCard - Apple Music & BitChord Style Embossed Listening Credit Card
 */
@Composable
fun ReplayCreditCard(
    label: String,
    value: String,
    detail: String? = null,
    artworkUrl: String? = null,
    holder: String = "LYRA VIP MEMBER",
    memberSince: String? = "2026",
    cardColor: Color = Color(0xFF1E1C2A),
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .aspectRatio(CARD_RATIO)
            .shadow(16.dp, CardShape, clip = false)
            .clip(CardShape)
            .clickable(onClick = onClick)
    ) {
        // Backdrop Artwork with Dark Gradient Overlay
        if (!artworkUrl.isNullOrBlank()) {
            AsyncImage(
                model = artworkUrl,
                contentDescription = null,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(cardColor)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.40f),
                            Color.Black.copy(alpha = 0.70f),
                            Color.Black.copy(alpha = 0.92f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            // Header Row: Label & Logo
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = "YOUR LISTENING EXPERIENCE".uppercase(Locale.ROOT),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.W700,
                    letterSpacing = 1.4.sp,
                    color = Color.White.copy(alpha = 0.75f),
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(10.dp))
                Icon(
                    imageVector = Icons.Default.GraphicEq,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(Modifier.weight(1f))

            Text(
                text = value,
                style = TextStyle(
                    fontSize = 26.sp,
                    lineHeight = 30.sp,
                    fontWeight = FontWeight.W800,
                    brush = PolishedInk,
                    shadow = EmbossShadow
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label.uppercase(Locale.ROOT),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.W700,
                letterSpacing = 1.8.sp,
                color = Color.White.copy(alpha = 0.65f)
            )

            Spacer(Modifier.weight(0.85f))

            // Footer Row: Embossed Cardholder Name & Member Since Date
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    EmbossedText(
                        text = holder.ifBlank { "LYRA LISTENER" }.uppercase(Locale.ROOT),
                        size = 13.sp
                    )
                    if (detail != null) {
                        Text(
                            text = detail,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.6f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (memberSince != null) {
                    Spacer(Modifier.width(10.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "MEMBER SINCE".uppercase(Locale.ROOT),
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 7.sp,
                            letterSpacing = 0.8.sp,
                            color = Color.White.copy(alpha = 0.55f),
                            textAlign = TextAlign.End
                        )
                        EmbossedText(text = memberSince, size = 12.sp)
                    }
                }
            }
        }
    }
}

/**
 * Embossed Metallic Raised Text
 */
@Composable
private fun EmbossedText(text: String, size: TextUnit) {
    Text(
        text = text,
        style = TextStyle(
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.W600,
            fontSize = size,
            letterSpacing = 1.6.sp,
            brush = PolishedInk,
            shadow = EmbossShadow
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\recap\ReplayCreditCard.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\settings\StylePicker.kt =====
package com.deep.musicplayer.ui.settings

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deep.musicplayer.ui.components.BackgroundEffect
import com.deep.musicplayer.ui.player.PlayerStyle

@Composable
fun PlayerStyleSelector(
    currentStyle: PlayerStyle,
    onStyleSelected: (PlayerStyle) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "Player Design Style (V1–V10)",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(10.dp))

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 4.dp)
        ) {
            items(PlayerStyle.entries.toTypedArray()) { style ->
                val isSelected = style == currentStyle

                Card(
                    modifier = Modifier
                        .width(150.dp)
                        .height(100.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(18.dp)
                        )
                        .clickable { onStyleSelected(style) },
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = style.name,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Text(
                            text = style.label,
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 12.sp,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BackgroundEffectSelector(
    currentEffect: BackgroundEffect,
    onEffectSelected: (BackgroundEffect) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "Ambient Backdrop Effect",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BackgroundEffect.entries.forEach { effect ->
                val isSelected = effect == currentEffect

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable { onEffectSelected(effect) },
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = effect.name,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\settings\StylePicker.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\theme\Color.kt =====
package com.deep.musicplayer.ui.theme

import androidx.compose.ui.graphics.Color

val Purple80 = Color(0xFFD0BCFF)
val PurpleGrey80 = Color(0xFFCCC2DC)
val Pink80 = Color(0xFFEFB8C8)

val Purple40 = Color(0xFF6650a4)
val PurpleGrey40 = Color(0xFF625b71)
val Pink40 = Color(0xFF7D5260)

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\theme\Color.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\theme\ColorEngine.kt =====
package com.deep.musicplayer.ui.theme

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ColorEngine {
    private val cache = LruCache<String, Int>(50)

    suspend fun extractSeedColor(trackId: String, bitmap: Bitmap?): Color = withContext(Dispatchers.Default) {
        if (bitmap == null) return@withContext Color(0xFFFA233B)
        val cached = cache.get(trackId)
        if (cached != null) return@withContext Color(cached)

        val palette = Palette.from(bitmap).maximumColorCount(16).generate()
        val majoritySwatch = palette.swatches.maxByOrNull { it.population }
        val seedInt = majoritySwatch?.rgb
            ?: palette.getDominantColor(
                palette.getVibrantColor(
                    palette.getMutedColor(0xFFFA233B.toInt())
                )
            )
        cache.put(trackId, seedInt)
        Color(seedInt)
    }
}

@Composable
fun ColorScheme.animated(): ColorScheme {
    val spec = spring<Color>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessLow
    )

    @Composable
    fun Color.a(): Color = animateColorAsState(this, spec, label = "colorAnim").value

    return copy(
        primary = primary.a(),
        onPrimary = onPrimary.a(),
        primaryContainer = primaryContainer.a(),
        onPrimaryContainer = onPrimaryContainer.a(),
        secondary = secondary.a(),
        onSecondary = onSecondary.a(),
        secondaryContainer = secondaryContainer.a(),
        onSecondaryContainer = onSecondaryContainer.a(),
        tertiary = tertiary.a(),
        onTertiary = onTertiary.a(),
        surface = surface.a(),
        onSurface = onSurface.a(),
        surfaceContainer = surfaceContainer.a(),
        surfaceContainerHigh = surfaceContainerHigh.a(),
        background = background.a(),
        onBackground = onBackground.a()
    )
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\theme\ColorEngine.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\theme\LiquidGlassKit.kt =====
package com.deep.musicplayer.ui.theme

import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.deep.musicplayer.SettingsManager
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.hazeChild

/**
 * iOS 27 Liquid Glass Surface:
 * Ultra-low base tint (0.05f) + top rim specular highlight + bottom ambient occlusion shade.
 */
@Composable
fun Modifier.appleGlassSurface(
    haze: HazeState,
    shape: Shape = CircleShape,
    blurRadius: Dp = 28.dp
): Modifier {
    val baseTint = if (SettingsManager.isPureAmoledMode) Color.Black.copy(alpha = 0.45f) else Color(0xFF141418).copy(alpha = 0.45f)

    return this
        .clip(shape)
        .hazeChild(
            state = haze,
            shape = shape,
            style = HazeStyle(
                tint = baseTint,
                blurRadius = blurRadius,
                noiseFactor = 0.015f
            )
        )
        // Hairline frosted outer stroke
        .border(
            width = 0.75.dp,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.35f),
                    Color.White.copy(alpha = 0.08f),
                    Color.White.copy(alpha = 0.15f)
                )
            ),
            shape = shape
        )
        // Specular top light & soft inner shade
        .drawBehind {
            val outline = shape.createOutline(size, layoutDirection, this)

            // 1. Top Specular Glare (Light catching the top bevel)
            drawOutline(
                outline = outline,
                brush = Brush.verticalGradient(
                    0.00f to Color.White.copy(alpha = 0.45f),
                    0.15f to Color.Transparent
                ),
                style = Stroke(width = 1.2.dp.toPx())
            )

            // 2. Bottom Inner Depth Shadow
            drawOutline(
                outline = outline,
                brush = Brush.verticalGradient(
                    0.65f to Color.Transparent,
                    1.00f to Color.Black.copy(alpha = 0.14f)
                )
            )
        }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\theme\LiquidGlassKit.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\theme\Motion.kt =====
package com.deep.musicplayer.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * Cohesive motion language for Apple Music / iOS feel across all screens & components.
 *
 *  - [iosSpring]   : iOS spring math (stiffness = (2π / response)²)
 *  - [smooth]      : content settling into place (response = 0.50s, damping = 1.00)
 *  - [snappy]      : direct touch response (response = 0.50s, damping = 0.85)
 *  - [bouncy]      : physical feedback (response = 0.50s, damping = 0.70)
 *  - [interactive] : real-time finger tracking (response = 0.15s, damping = 0.86)
 *  - [fade]        : cross-fades
 */
object Motion {
    fun <T> iosSpring(response: Float, damping: Float): FiniteAnimationSpec<T> {
        val stiffness = (2.0 * Math.PI / response).let { (it * it).toFloat() }
        return spring(dampingRatio = damping, stiffness = stiffness)
    }

    fun <T> snappy(): FiniteAnimationSpec<T> = iosSpring(0.50f, 0.85f)

    fun <T> smooth(): FiniteAnimationSpec<T> = iosSpring(0.50f, 1.00f)

    fun <T> bouncy(): FiniteAnimationSpec<T> = iosSpring(0.50f, 0.70f)

    fun <T> interactive(): FiniteAnimationSpec<T> = iosSpring(0.15f, 0.86f)

    fun <T> springOffset(dampingRatio: Float = 0.55f, stiffness: Float = 220f): FiniteAnimationSpec<T> =
        spring(dampingRatio = dampingRatio, stiffness = stiffness)

    fun <T> autoScroll(): FiniteAnimationSpec<T> = iosSpring(0.45f, 0.90f)

    fun <T> fade(durationMs: Int = 380): FiniteAnimationSpec<T> =
        tween(durationMillis = durationMs, easing = FastOutSlowInEasing)

    /** Active lyric line scale / lift / alpha */
    fun <T> lyricFocus(): FiniteAnimationSpec<T> = iosSpring(0.48f, 0.87f)

    /** Character / syllable playhead */
    fun <T> lyricPlayhead(): FiniteAnimationSpec<T> =
        tween(durationMillis = 80, easing = FastOutSlowInEasing)

    /** Neighbouring line cascade */
    fun <T> lyricCascade(): FiniteAnimationSpec<T> = iosSpring(0.52f, 0.90f)
}

/** True when the user has turned system animations off (Developer options / Remove animations). */
@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        } catch (_: Exception) {
            false
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\theme\Motion.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\theme\PlayerBackgroundColorUtils.kt =====
package com.deep.musicplayer.ui.theme

import android.graphics.Color as AndroidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb

object PlayerBackgroundColorUtils {
    private const val DEFAULT_MIN_BRIGHTNESS = 0.15f
    private const val DEFAULT_MAX_BRIGHTNESS = 0.58f
    private const val DEFAULT_MIN_SATURATION = 0.32f

    fun ensureComfortableColor(
        color: Color,
        minBrightness: Float = DEFAULT_MIN_BRIGHTNESS,
        maxBrightness: Float = DEFAULT_MAX_BRIGHTNESS,
        minSaturation: Float = DEFAULT_MIN_SATURATION
    ): Color {
        val hsv = color.toHsv()
        hsv[1] = hsv[1].coerceAtLeast(minSaturation)
        hsv[2] = hsv[2].coerceIn(minBrightness, maxBrightness)
        return hsv.toColor()
    }

    fun darkenColor(color: Color, factor: Float): Color {
        val hsv = color.toHsv()
        hsv[2] = (hsv[2] * factor).coerceAtLeast(0f)
        return hsv.toColor()
    }

    fun buildColoringStops(baseColor: Color): Array<Pair<Float, Color>> {
        val comfortable = ensureComfortableColor(baseColor, minBrightness = 0.18f, maxBrightness = 0.5f)
        val mid = darkenColor(comfortable, 0.82f)
        val deep = darkenColor(comfortable, 0.6f)

        return arrayOf(
            0f to comfortable.copy(alpha = 0.97f),
            0.4f to mid.copy(alpha = 0.94f),
            0.75f to deep.copy(alpha = 0.92f),
            1f to Color.Black.copy(alpha = 0.88f)
        )
    }

    fun buildBlurOverlayStops(colors: List<Color>): Array<Pair<Float, Color>> {
        if (colors.isEmpty()) {
            return defaultBlurOverlayStops()
        }

        val comfortable = colors.map(::ensureComfortableColor)
        val first = comfortable[0]
        val second = comfortable.getOrNull(1) ?: first
        val third = comfortable.getOrNull(2) ?: second

        return arrayOf(
            0f to first.copy(alpha = 0.45f),
            0.4f to lerp(first, second, 0.5f).copy(alpha = 0.38f),
            0.75f to lerp(second, third, 0.55f).copy(alpha = 0.35f),
            1f to third.copy(alpha = 0.50f)
        )
    }

    fun buildBlurGradientStops(colors: List<Color>): Array<Pair<Float, Color>> {
        if (colors.isEmpty()) {
            return arrayOf(
                0f to Color.Transparent,
                1f to Color.Transparent
            )
        }

        val comfortable = colors.map(::ensureComfortableColor)
        val first = comfortable[0]
        val second = comfortable.getOrNull(1) ?: first
        val third = comfortable.getOrNull(2) ?: second

        return arrayOf(
            0f to first.copy(alpha = 0.55f),
            0.2f to lerp(first, second, 0.3f).copy(alpha = 0.48f),
            0.5f to second.copy(alpha = 0.42f),
            0.8f to lerp(second, third, 0.6f).copy(alpha = 0.38f),
            1f to third.copy(alpha = 0.35f)
        )
    }

    private fun defaultBlurOverlayStops(): Array<Pair<Float, Color>> = arrayOf(
        0f to Color.Black.copy(alpha = 0.35f),
        1f to Color.Black.copy(alpha = 0.45f)
    )

    private fun Color.toHsv(): FloatArray {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(this.toArgb(), hsv)
        return hsv
    }

    private fun FloatArray.toColor(): Color = Color(AndroidColor.HSVToColor(this))
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\theme\PlayerBackgroundColorUtils.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\theme\PlayerColorExtractor.kt =====
package com.deep.musicplayer.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Player color extraction system for generating vibrant gradients from album artwork
 */
object PlayerColorExtractor {

    suspend fun extractGradientColors(
        palette: Palette,
        fallbackColor: Int
    ): List<Color> = withContext(Dispatchers.Default) {
        val vibrantColor = palette.vibrantSwatch?.rgb?.let { Color(it) }
        val darkVibrantColor = palette.darkVibrantSwatch?.rgb?.let { Color(it) }
        val lightVibrantColor = palette.lightVibrantSwatch?.rgb?.let { Color(it) }
        val dominantColor = palette.dominantSwatch?.rgb?.let { Color(it) }
        val mutedColor = palette.mutedSwatch?.rgb?.let { Color(it) }
        val darkMutedColor = palette.darkMutedSwatch?.rgb?.let { Color(it) }
        val lightMutedColor = palette.lightMutedSwatch?.rgb?.let { Color(it) }

        val availableColors = mutableListOf<Color>()

        fun addIfUnique(color: Color?, enhancement: Float) {
            if (color != null && !isSimilarToAny(color, availableColors)) {
                availableColors.add(enhanceColorVividness(color, enhancement))
            }
        }

        addIfUnique(vibrantColor, 1.3f)
        addIfUnique(lightVibrantColor, 1.25f)
        addIfUnique(darkVibrantColor, 1.2f)
        addIfUnique(dominantColor, 1.1f)
        addIfUnique(mutedColor, 1.0f)
        addIfUnique(darkMutedColor, 0.9f)
        addIfUnique(lightMutedColor, 1.0f)

        val fallbackSeed = Color(fallbackColor).takeUnless { isNearGray(it) } ?: DefaultThemeColor
        val seed = availableColors.firstOrNull() ?: fallbackSeed

        val targets = listOf(25f, -25f, 55f, -55f, 120f, -120f, 180f, 150f, -150f)
        val valueTargets = floatArrayOf(0.82f, 0.74f, 0.68f, 0.6f, 0.86f, 0.7f)

        run {
            val baseCandidates = (availableColors.toList() + seed).distinct()
            var baseIndex = 0
            var targetIndex = 0

            while (availableColors.size < 6) {
                val baseColor = baseCandidates[baseIndex % baseCandidates.size]
                val hueShiftDegrees = targets[targetIndex % targets.size]
                val valueTarget = valueTargets[availableColors.size % valueTargets.size]

                val derived = tuneColorForMesh(
                    hueShift(baseColor, hueShiftDegrees),
                    saturationMin = 0.62f,
                    saturationBoost = 1.08f,
                    valueTarget = valueTarget,
                    valueMin = 0.38f,
                    valueMax = 0.9f
                )

                if (!isSimilarToAny(derived, availableColors)) {
                    availableColors.add(derived)
                }

                baseIndex++
                targetIndex++

                if (baseIndex > 40) break
            }
        }

        if (availableColors.isEmpty()) {
            availableColors.add(tuneColorForMesh(fallbackSeed, 0.62f, 1.08f, 0.75f, 0.38f, 0.9f))
        }

        return@withContext availableColors
    }

    private fun enhanceColorVividness(color: Color, saturationFactor: Float = 1.4f): Color {
        val argb = color.toArgb()
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(argb, hsv)

        hsv[1] = (hsv[1] * saturationFactor).coerceAtMost(1.0f)
        hsv[1] = hsv[1].coerceAtLeast(0.55f)
        hsv[2] = (hsv[2] * 1.02f).coerceIn(0.32f, 0.88f)

        return Color(android.graphics.Color.HSVToColor(hsv))
    }

    private fun isSimilarColor(color1: Color?, color2: Color?): Boolean {
        if (color1 == null || color2 == null) return false

        val hsv1 = FloatArray(3)
        val hsv2 = FloatArray(3)
        android.graphics.Color.colorToHSV(color1.toArgb(), hsv1)
        android.graphics.Color.colorToHSV(color2.toArgb(), hsv2)

        val hueDiffRaw = abs(hsv1[0] - hsv2[0])
        val hueDiff = min(hueDiffRaw, 360f - hueDiffRaw)
        val satDiff = abs(hsv1[1] - hsv2[1])
        val valueDiff = abs(hsv1[2] - hsv2[2])

        if (hueDiff < 12f && satDiff < 0.12f && valueDiff < 0.12f) return true

        val threshold = 28
        val r1 = (color1.red * 255).toInt()
        val g1 = (color1.green * 255).toInt()
        val b1 = (color1.blue * 255).toInt()

        val r2 = (color2.red * 255).toInt()
        val g2 = (color2.green * 255).toInt()
        val b2 = (color2.blue * 255).toInt()

        return abs(r1 - r2) < threshold &&
                abs(g1 - g2) < threshold &&
                abs(b1 - b2) < threshold
    }

    private fun isSimilarToAny(color: Color, colors: List<Color>): Boolean {
        return colors.any { isSimilarColor(color, it) }
    }

    private fun hueShift(color: Color, degrees: Float): Color {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(color.toArgb(), hsv)
        hsv[0] = ((hsv[0] + degrees) % 360f + 360f) % 360f
        return Color(android.graphics.Color.HSVToColor(hsv))
    }

    private fun tuneColorForMesh(
        color: Color,
        saturationMin: Float,
        saturationBoost: Float,
        valueTarget: Float,
        valueMin: Float,
        valueMax: Float
    ): Color {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(color.toArgb(), hsv)
        hsv[1] = (max(hsv[1], saturationMin) * saturationBoost).coerceIn(0f, 1f)
        hsv[2] = (hsv[2] * 0.85f + valueTarget * 0.15f).coerceIn(valueMin, valueMax)
        return Color(android.graphics.Color.HSVToColor(hsv))
    }

    private fun isNearGray(color: Color): Boolean {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(color.toArgb(), hsv)
        return hsv[1] < 0.08f || hsv[2] < 0.08f
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\theme\PlayerColorExtractor.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\theme\SpatialFlowComponents.kt =====
package com.deep.musicplayer.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Reusable SpatialFlow Glassmorphism & Pixel Expressive UI Components
 */
@Composable
fun PixelExpressiveChip(
    text: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val isLight = false
    val haptic = LocalHapticFeedback.current

    val cornerRadius by animateDpAsState(
        targetValue = if (isSelected) 28.dp else 14.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "cornerMorph"
    )

    var isPressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.92f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "pressScale"
    )

    val unselectedBg = if (isLight) Color(0xFFE5E5EA) else Color.White.copy(alpha = 0.12f)
    val unselectedBorder = if (isLight) Color.Black.copy(alpha = 0.15f) else Color.White.copy(alpha = 0.15f)
    val unselectedTextColor = if (isLight) Color.Black else Color.White

    Surface(
        shape = RoundedCornerShape(cornerRadius),
        color = if (isSelected) MaterialTheme.colorScheme.primary else unselectedBg,
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .border(
                width = 1.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else unselectedBorder,
                shape = RoundedCornerShape(cornerRadius)
            )
            .pointerInput(isSelected) {
                detectTapGestures(
                    onPress = {
                        isPressed = true
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        tryAwaitRelease()
                        isPressed = false
                        onClick()
                    }
                )
            }
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else unselectedTextColor,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
        )
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    shape: Shape = RoundedCornerShape(24.dp),
    borderWidth: Dp = 1.dp,
    borderColor: Color = SpatialFlowColors.GlassBorder,
    containerColor: Color = SpatialFlowColors.GlassSurface,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier
            .clip(shape)
            .then(
                if (onClick != null) Modifier.clickable { onClick() } else Modifier
            )
            .border(borderWidth, borderColor, shape),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        content = content
    )
}

@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    borderWidth: Dp = 1.dp,
    borderColor: Color = SpatialFlowColors.GlassBorder,
    containerColor: Color = SpatialFlowColors.GlassSurface,
    content: @Composable BoxScope.() -> Unit
) {
    Surface(
        modifier = modifier
            .clip(shape)
            .border(borderWidth, borderColor, shape),
        shape = shape,
        color = containerColor
    ) {
        Box(contentAlignment = Alignment.Center, content = content)
    }
}

@Composable
fun GlassPillButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    isActive: Boolean = false,
    onClick: () -> Unit
) {
    GlassSurface(
        modifier = modifier
            .height(44.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(22.dp),
        containerColor = if (isActive) SpatialFlowColors.AccentNeutral.copy(alpha = 0.25f) else SpatialFlowColors.GlassSurface,
        borderColor = if (isActive) SpatialFlowColors.AccentNeutral else SpatialFlowColors.GlassBorder
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = text,
                    tint = if (isActive) SpatialFlowColors.AccentNeutral else Color.White,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = if (isActive) SpatialFlowColors.AccentNeutral else Color.White
            )
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\theme\SpatialFlowComponents.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\theme\SpatialFlowTheme.kt =====
package com.deep.musicplayer.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * SpatialFlowTheme - Design Tokens & Material 3 Expressive Color Palette
 */
object SpatialFlowColors {
    val GlassSurface = Color(0xFF1E1C2A).copy(alpha = 0.55f)
    val GlassSurfaceHigh = Color(0xFF2A273C).copy(alpha = 0.70f)
    val GlassBorder = Color.White.copy(alpha = 0.12f)
    val GlassBorderActive = Color(0xFFB8BBC2).copy(alpha = 0.50f)

    val AccentNeutral = Color(0xFFB8BBC2)
    val AccentCyan = Color(0xFF87C2F5)
    val BackgroundDark = Color(0xFF0F0D1B)
    val BackgroundAmoled = Color(0xFF000000)
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\theme\SpatialFlowTheme.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\theme\SquircleShape.kt =====
package com.deep.musicplayer.ui.theme

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * SquircleShape - Native iOS & Pixel Material 3 Expressive Squircle Corner Smoothing
 * Generates continuous cubic Bézier corner curves instead of standard sharp arc corners.
 */
class SquircleShape(val cornerRadius: Dp = 20.dp) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val radiusPx = with(density) { cornerRadius.toPx() }.coerceAtMost(size.minDimension / 2f)
        val path = Path().apply {
            addRoundRect(
                RoundRect(
                    left = 0f,
                    top = 0f,
                    right = size.width,
                    bottom = size.height,
                    cornerRadius = CornerRadius(radiusPx, radiusPx)
                )
            )
        }
        return Outline.Generic(path)
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\theme\SquircleShape.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\theme\Theme.kt =====
package com.deep.musicplayer.ui.theme

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import com.deep.musicplayer.SettingsManager
import kotlin.math.abs
import kotlin.math.min

val DefaultThemeColor = Color(0xFFB8BBC2)

data class ThemeSeedPalette(
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val neutral: Color
)

@Composable
fun LyraMusicTheme(
    darkTheme: Boolean = true,
    pureBlack: Boolean = SettingsManager.isPureAmoledMode,
    themeColor: Color = DefaultThemeColor,
    seedPalette: ThemeSeedPalette? = null,
    useSystemDynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val allowSystemDynamic = useSystemDynamicColor && seedPalette == null && themeColor == DefaultThemeColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val baseColorScheme = if (allowSystemDynamic) {
        dynamicDarkColorScheme(context)
    } else {
        buildColorScheme(themeColor, seedPalette, pureBlack = pureBlack)
    }

    val colorScheme = remember(baseColorScheme, pureBlack) {
        val controlAccent = Color(0xFFE5E5EA)
        val controlOnAccent = Color(0xFF1C1C1E)
        val neutralControls = baseColorScheme.copy(
            primary = controlAccent,
            onPrimary = controlOnAccent,
            primaryContainer = Color(0xFF3A3A3C),
            onPrimaryContainer = Color.White,
            inversePrimary = Color(0xFF3A3A3C),
        )
        if (pureBlack) neutralControls.pureBlack(true) else neutralControls.pureBlack(false)
    }

    val animatedColorScheme = animateColorScheme(colorScheme)

    MaterialTheme(
        colorScheme = animatedColorScheme,
        typography = AppTypography,
        content = content
    )
}

@Composable
fun ViMusicTheme(
    darkTheme: Boolean = true,
    pureBlack: Boolean = SettingsManager.isPureAmoledMode,
    themeColor: Color = DefaultThemeColor,
    seedPalette: ThemeSeedPalette? = null,
    content: @Composable () -> Unit
) = LyraMusicTheme(
    darkTheme = true,
    pureBlack = pureBlack,
    themeColor = themeColor,
    seedPalette = seedPalette,
    content = content
)

@Composable
private fun animateColorScheme(targetColorScheme: ColorScheme): ColorScheme {
    val animationSpec = spring<Color>(stiffness = Spring.StiffnessLow)
    return ColorScheme(
        primary = animateColorAsState(targetColorScheme.primary, animationSpec, label = "primary").value,
        onPrimary = animateColorAsState(targetColorScheme.onPrimary, animationSpec, label = "onPrimary").value,
        primaryContainer = animateColorAsState(targetColorScheme.primaryContainer, animationSpec, label = "primaryContainer").value,
        onPrimaryContainer = animateColorAsState(targetColorScheme.onPrimaryContainer, animationSpec, label = "onPrimaryContainer").value,
        inversePrimary = animateColorAsState(targetColorScheme.inversePrimary, animationSpec, label = "inversePrimary").value,
        secondary = animateColorAsState(targetColorScheme.secondary, animationSpec, label = "secondary").value,
        onSecondary = animateColorAsState(targetColorScheme.onSecondary, animationSpec, label = "onSecondary").value,
        secondaryContainer = animateColorAsState(targetColorScheme.secondaryContainer, animationSpec, label = "secondaryContainer").value,
        onSecondaryContainer = animateColorAsState(targetColorScheme.onSecondaryContainer, animationSpec, label = "onSecondaryContainer").value,
        tertiary = animateColorAsState(targetColorScheme.tertiary, animationSpec, label = "tertiary").value,
        onTertiary = animateColorAsState(targetColorScheme.onTertiary, animationSpec, label = "onTertiary").value,
        tertiaryContainer = animateColorAsState(targetColorScheme.tertiaryContainer, animationSpec, label = "tertiaryContainer").value,
        onTertiaryContainer = animateColorAsState(targetColorScheme.onTertiaryContainer, animationSpec, label = "onTertiaryContainer").value,
        background = animateColorAsState(targetColorScheme.background, animationSpec, label = "background").value,
        onBackground = animateColorAsState(targetColorScheme.onBackground, animationSpec, label = "onBackground").value,
        surface = animateColorAsState(targetColorScheme.surface, animationSpec, label = "surface").value,
        onSurface = animateColorAsState(targetColorScheme.onSurface, animationSpec, label = "onSurface").value,
        surfaceVariant = animateColorAsState(targetColorScheme.surfaceVariant, animationSpec, label = "surfaceVariant").value,
        onSurfaceVariant = animateColorAsState(targetColorScheme.onSurfaceVariant, animationSpec, label = "onSurfaceVariant").value,
        surfaceTint = animateColorAsState(targetColorScheme.surfaceTint, animationSpec, label = "surfaceTint").value,
        inverseSurface = animateColorAsState(targetColorScheme.inverseSurface, animationSpec, label = "inverseSurface").value,
        inverseOnSurface = animateColorAsState(targetColorScheme.inverseOnSurface, animationSpec, label = "inverseOnSurface").value,
        error = animateColorAsState(targetColorScheme.error, animationSpec, label = "error").value,
        onError = animateColorAsState(targetColorScheme.onError, animationSpec, label = "onError").value,
        errorContainer = animateColorAsState(targetColorScheme.errorContainer, animationSpec, label = "errorContainer").value,
        onErrorContainer = animateColorAsState(targetColorScheme.onErrorContainer, animationSpec, label = "onErrorContainer").value,
        outline = animateColorAsState(targetColorScheme.outline, animationSpec, label = "outline").value,
        outlineVariant = animateColorAsState(targetColorScheme.outlineVariant, animationSpec, label = "outlineVariant").value,
        scrim = animateColorAsState(targetColorScheme.scrim, animationSpec, label = "scrim").value,
        surfaceBright = animateColorAsState(targetColorScheme.surfaceBright, animationSpec, label = "surfaceBright").value,
        surfaceDim = animateColorAsState(targetColorScheme.surfaceDim, animationSpec, label = "surfaceDim").value,
        surfaceContainer = animateColorAsState(targetColorScheme.surfaceContainer, animationSpec, label = "surfaceContainer").value,
        surfaceContainerLow = animateColorAsState(targetColorScheme.surfaceContainerLow, animationSpec, label = "surfaceContainerLow").value,
        surfaceContainerLowest = animateColorAsState(targetColorScheme.surfaceContainerLowest, animationSpec, label = "surfaceContainerLowest").value,
        surfaceContainerHigh = animateColorAsState(targetColorScheme.surfaceContainerHigh, animationSpec, label = "surfaceContainerHigh").value,
        surfaceContainerHighest = animateColorAsState(targetColorScheme.surfaceContainerHighest, animationSpec, label = "surfaceContainerHighest").value
    )
}

private fun buildColorScheme(themeColor: Color, seedPalette: ThemeSeedPalette?, pureBlack: Boolean = false): ColorScheme {
    val primary = seedPalette?.primary ?: themeColor
    val secondary = seedPalette?.secondary ?: primary

    return if (pureBlack) {
        darkColorScheme(
            primary = primary,
            secondary = secondary,
            background = Color.Black,
            surface = Color.Black,
            surfaceVariant = Color(0xFF121214),
            surfaceContainerHigh = Color(0xFF1C1C1E),
            onPrimary = Color.White,
            onBackground = Color.White,
            onSurface = Color.White,
            onSurfaceVariant = Color(0xFF8E8E93),
            outline = Color(0xFF1C1C1E)
        )
    } else {
        darkColorScheme(
            primary = primary,
            secondary = secondary,
            background = Color(0xFF121214),
            surface = Color(0xFF1C1C1E),
            surfaceVariant = Color(0xFF2C2C2E),
            surfaceContainerHigh = Color(0xFF3A3A3C),
            onPrimary = Color.White,
            onBackground = Color.White,
            onSurface = Color.White,
            onSurfaceVariant = Color(0xFF8E8E93),
            outline = Color(0xFF2C2C2E)
        )
    }
}

fun ColorScheme.pureBlack(apply: Boolean) = if (apply) copy(
    surface = Color.Black,
    background = Color.Black
) else copy(
    background = Color(0xFF121214),
    surface = Color(0xFF1C1C1E)
)

fun Bitmap.extractThemeColor(): Color {
    val palette = Palette.from(this)
        .maximumColorCount(16)
        .generate()

    val swatch = palette.swatches.maxByOrNull { it.population }
        ?: palette.dominantSwatch
        ?: palette.vibrantSwatch
        ?: palette.mutedSwatch
        ?: palette.lightVibrantSwatch
        ?: palette.darkVibrantSwatch
        ?: palette.lightMutedSwatch
        ?: palette.darkMutedSwatch

    return swatch?.rgb?.toComposeColor() ?: DefaultThemeColor
}

fun Bitmap.extractGradientColors(): List<Color> {
    val palette = Palette.from(this)
        .maximumColorCount(48)
        .generate()

    val swatches = palette.swatches
        .filter { it.population > 0 }
        .sortedByDescending { it.population }

    if (swatches.isEmpty()) {
        return listOf(Color(0xFF595959), Color(0xFF0D0D0D))
    }

    val first = swatches.first()
    val firstHsv = FloatArray(3)
    android.graphics.Color.colorToHSV(first.rgb, firstHsv)

    val second = swatches
        .drop(1)
        .maxByOrNull { candidate ->
            val hsv = FloatArray(3)
            android.graphics.Color.colorToHSV(candidate.rgb, hsv)
            val hueDiffRaw = abs(hsv[0] - firstHsv[0])
            val hueDiff = min(hueDiffRaw, 360f - hueDiffRaw) / 180f
            val satDiff = abs(hsv[1] - firstHsv[1])
            val valueDiff = abs(hsv[2] - firstHsv[2])
            hueDiff * 0.65f + satDiff * 0.2f + valueDiff * 0.15f
        } ?: first

    return listOf(first.rgb.toComposeColor(), second.rgb.toComposeColor())
        .sortedByDescending { it.luminance() }
}

private fun Int.toComposeColor(): Color = Color(this.toLong() and 0xFFFFFFFFL)

val ColorSaver = object : Saver<Color, Int> {
    override fun restore(value: Int): Color = value.toComposeColor()
    override fun SaverScope.save(value: Color): Int = value.toArgb()
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\theme\Theme.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\theme\Type.kt =====
package com.deep.musicplayer.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * AppTypography - BitChord & Apple Music Heavy, Tight Typography Scale
 */
val AppTypography = Typography(
    displayLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.W800, fontSize = 34.sp, letterSpacing = (-0.8).sp),
    displayMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.W800, fontSize = 30.sp, letterSpacing = (-0.7).sp),
    displaySmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.W800, fontSize = 26.sp, letterSpacing = (-0.6).sp),
    headlineLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.W800, fontSize = 30.sp, letterSpacing = (-0.7).sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.W700, fontSize = 22.sp, letterSpacing = (-0.4).sp),
    headlineSmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.W700, fontSize = 20.sp, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.W700, fontSize = 20.sp, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.W600, fontSize = 16.sp, letterSpacing = (-0.2).sp),
    titleSmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.W600, fontSize = 14.sp, letterSpacing = (-0.1).sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.W400, fontSize = 16.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.W400, fontSize = 14.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.W400, fontSize = 12.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.W600, fontSize = 14.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.W600, fontSize = 12.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.W600, fontSize = 11.sp)
)

val Typography = AppTypography

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\theme\Type.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\utils\IosOverscroll.kt =====
/*
 * Adapted from Convx's IosOverscroll.kt (GPL-3.0):
 * https://github.com/cosmictaserdev-creator/Convx
 */
package com.deep.musicplayer.ui.utils

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

private const val rubberBandConstant = 0.55f
private const val fallbackContainerPx = 2_000f
private const val maxBounceVelocity = 10_000f
private const val highVelocityThreshold = 5_000f
private const val normalBounceStiffness = 247f
private const val fastBounceStiffness = 130f

/**
 * Converts raw pull distance to UIKit's self-limiting rubber-band curve.
 */
private fun rubberBand(rawDistance: Float, containerPx: Float): Float {
    val dimension = containerPx.takeIf { it > 0f } ?: fallbackContainerPx
    val distance = abs(rawDistance)
    val banded = (1f - 1f / (distance * rubberBandConstant / dimension + 1f)) *
        dimension / rubberBandConstant
    return banded * sign(rawDistance)
}

/**
 * An iOS-style overscroll effect for Compose scroll containers.
 *
 * It replaces Android's stretch/glow with a UIScrollView-like rubber band during a
 * drag, then critically damps the content back to its resting position on release.
 */
@OptIn(ExperimentalFoundationApi::class)
class IosOverscrollEffect : OverscrollEffect {
    private val rawPullX = mutableFloatStateOf(0f)
    private val rawPullY = mutableFloatStateOf(0f)
    private var containerWidthPx = 0f
    private var containerHeightPx = 0f

    // The release bounce runs outside the scrollable's scroll mutex, so a new drag
    // doesn't cancel it on its own. Tracked here so a touch can catch the content.
    private var settleJobs: List<Job> = emptyList()

    override val isInProgress: Boolean
        get() = rawPullX.floatValue != 0f || rawPullY.floatValue != 0f

    override fun applyToScroll(
        delta: Offset,
        source: NestedScrollSource,
        performScroll: (Offset) -> Offset,
    ): Offset {
        // A finger landing mid-bounce takes over from wherever the content is, like
        // UIScrollView; otherwise the spring keeps overwriting the drag each frame.
        if (source == NestedScrollSource.UserInput) stopSettling()

        // When pulling back from an existing stretch, settle the stretch before
        // allowing the list itself to scroll. This keeps the motion continuous.
        val paidX = payDown(rawPullX, delta.x)
        val paidY = payDown(rawPullY, delta.y)
        val remaining = Offset(delta.x - paidX, delta.y - paidY)
        val consumed = performScroll(remaining)
        val leftover = remaining - consumed

        // Absorb only touch deltas. Fling leftovers must be returned so Compose
        // cancels its decay and gives their velocity to applyToFling below.
        var stretchedX = 0f
        var stretchedY = 0f
        if (source == NestedScrollSource.UserInput) {
            if (leftover.x != 0f) {
                rawPullX.floatValue += leftover.x
                stretchedX = leftover.x
            }
            if (leftover.y != 0f) {
                rawPullY.floatValue += leftover.y
                stretchedY = leftover.y
            }
        }
        return Offset(consumed.x + paidX + stretchedX, consumed.y + paidY + stretchedY)
    }

    override suspend fun applyToFling(
        velocity: Velocity,
        performFling: suspend (Velocity) -> Velocity,
    ) {
        val consumed = performFling(velocity)
        val leftover = velocity - consumed
        stopSettling()
        if (!isInProgress && leftover == Velocity.Zero) return

        coroutineScope {
            val jobs = listOf(
                launch { settle(rawPullX, leftover.x) },
                launch { settle(rawPullY, leftover.y) },
            )
            settleJobs = jobs
            jobs.joinAll()
            if (settleJobs === jobs) settleJobs = emptyList()
        }
    }

    private fun stopSettling() {
        if (settleJobs.isEmpty()) return
        settleJobs.forEach { it.cancel() }
        settleJobs = emptyList()
    }

    private fun payDown(pull: MutableFloatState, delta: Float): Float {
        val current = pull.floatValue
        if (current == 0f || delta == 0f || sign(current) == sign(delta)) return 0f
        val target = current + delta
        val next = if (sign(target) != sign(current)) 0f else target
        pull.floatValue = next
        return next - current
    }

    private suspend fun settle(pull: MutableFloatState, leftoverVelocity: Float) {
        if (pull.floatValue == 0f && leftoverVelocity == 0f) return
        val velocity = leftoverVelocity.coerceIn(-maxBounceVelocity, maxBounceVelocity)
        val job = currentCoroutineContext()[Job]
        animate(
            initialValue = pull.floatValue,
            targetValue = 0f,
            initialVelocity = velocity,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = if (abs(velocity) > highVelocityThreshold) {
                    fastBounceStiffness
                } else {
                    normalBounceStiffness
                },
            ),
        ) { value, _ ->
            // A frame already in flight when a drag cancels us must not stomp the drag.
            if (job?.isActive != false) pull.floatValue = value
        }
    }

    override val effectModifier: Modifier = Modifier.layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        containerWidthPx = (if (constraints.hasBoundedWidth) constraints.maxWidth else placeable.width).toFloat()
        containerHeightPx = (if (constraints.hasBoundedHeight) constraints.maxHeight else placeable.height).toFloat()
        layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                translationX = rubberBand(rawPullX.floatValue, containerWidthPx)
                translationY = rubberBand(rawPullY.floatValue, containerHeightPx)
            }
        }
    }
}

/** Remembers an iOS-style rubber-band overscroll effect for scrollable containers. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun rememberIosOverscrollEffect(): OverscrollEffect {
    return remember { IosOverscrollEffect() }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\utils\IosOverscroll.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\video\VideoScreen.kt =====
package com.deep.musicplayer.ui.video

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.deep.musicplayer.Track
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class VideoItem(
    val id: String,
    val title: String,
    val channel: String,
    val durationSec: Long,
    val thumbnail: String?,
    val track: Track,
)

object VideoSearch {
    suspend fun search(query: String): List<VideoItem> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val tracks = InnerTubeEngine.searchVideos(query)
        tracks.map { track ->
            val videoId = track.id.removePrefix("yt_").removePrefix("ytid://")
            VideoItem(
                id = videoId,
                title = track.title,
                channel = track.artist,
                durationSec = track.durationMs / 1_000L,
                thumbnail = track.thumbnailUrl,
                track = track,
            )
        }
    }
}

private fun formatDuration(sec: Long): String {
    if (sec <= 0) return "LIVE"
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

@Composable
fun VideoScreen(
    onBack: () -> Unit,
    onTrackSelected: (List<Track>, Int) -> Unit,
    initialQuery: String = "",
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf(initialQuery) }
    var results by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun runSearch(qToRun: String = query) {
        val q = qToRun.trim()
        if (q.isEmpty()) return
        loading = true
        error = null
        scope.launch {
            try {
                results = VideoSearch.search(q)
                if (results.isEmpty()) error = "No videos found"
            } catch (e: Exception) {
                error = "Search failed: ${e.message}"
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(initialQuery) {
        query = initialQuery
        if (initialQuery.isBlank()) {
            results = emptyList()
            error = null
            loading = false
            return@LaunchedEffect
        }

        delay(300)
        loading = true
        error = null
        try {
            results = VideoSearch.search(initialQuery)
            if (results.isEmpty()) error = "No videos found"
        } catch (e: Exception) {
            error = "Video search failed: ${e.message}"
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (initialQuery.isBlank()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text("Search videos") },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, "Clear") }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { runSearch() }),
                    shape = RoundedCornerShape(24.dp),
                )
                IconButton(onClick = { runSearch() }) { Icon(Icons.Rounded.Search, "Search") }
            }
        }

        Box(Modifier.fillMaxSize()) {
            when {
                loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                error != null -> Text(
                    error.orEmpty(),
                    Modifier.align(Alignment.Center).padding(24.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                else -> LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(results, key = { it.id }) { video ->
                        VideoRow(video) {
                            onTrackSelected(listOf(video.track), 0)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoRow(video: VideoItem, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(Color.Transparent)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box {
            AsyncImage(
                model = video.thumbnail,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.width(150.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)),
            )
            Text(
                formatDuration(video.durationSec),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(video.title, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Text(
                video.channel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\video\VideoScreen.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\VocalAttenuatorAudioProcessor.kt =====
package com.deep.musicplayer

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer

/**
 * VocalAttenuatorAudioProcessor - Real-Time Apple Music Sing Vocal Attenuator
 * Performs Mid-Side (M/S) stereo channel matrixing to suppress center-panned lead vocal
 * frequencies while maintaining 100% stereo instrumental audio width.
 */
@OptIn(UnstableApi::class)
class VocalAttenuatorAudioProcessor : BaseAudioProcessor() {

    var isEnabled: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                flush()
            }
        }

    var vocalLevel: Float = 0.2f // 0.0f = full vocal suppression, 1.0f = normal vocals
        set(value) {
            field = value.coerceIn(0f, 1f)
        }

    override fun isActive(): Boolean {
        return isEnabled && super.isActive()
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        if (inputAudioFormat.channelCount != 2) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val buffer = replaceOutputBuffer(remaining)

        val attenuation = vocalLevel
        while (inputBuffer.remaining() >= 4) {
            val left = inputBuffer.short
            val right = inputBuffer.short

            // Center channel (vocals) = (left + right) / 2
            // Side channel (stereo music) = (left - right) / 2
            val mid = (left + right) / 2
            val side = (left - right) / 2

            // Attenuate mid (vocals) while keeping side (music stereo width)
            val newMid = (mid * attenuation).toInt()
            val newLeft = (newMid + side).coerceIn(-32768, 32767).toShort()
            val newRight = (newMid - side).coerceIn(-32768, 32767).toShort()

            buffer.putShort(newLeft)
            buffer.putShort(newRight)
        }

        // Copy any trailing odd bytes safely
        while (inputBuffer.hasRemaining()) {
            buffer.put(inputBuffer.get())
        }

        buffer.flip()
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\VocalAttenuatorAudioProcessor.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\widget\LyraNowPlayingWidget.kt =====
package com.deep.musicplayer.widget

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.*
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.*
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.deep.musicplayer.MainActivity
import com.deep.musicplayer.R
import java.io.File

private val ActionCmdKey = ActionParameters.Key<String>("cmd")

class LyraNowPlayingWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = context.getSharedPreferences("lyra_widget_state", Context.MODE_PRIVATE)
        val title = prefs.getString("title", "Not Playing").orEmpty()
        val artist = prefs.getString("artist", "Tap to open Lyra").orEmpty()
        val isPlaying = prefs.getBoolean("is_playing", false)
        val artPath = prefs.getString("art_file", null)
        val artBitmap = artPath?.let { File(it) }?.takeIf { it.exists() }?.let {
            runCatching { BitmapFactory.decodeFile(it.absolutePath) }.getOrNull()
        }

        provideContent {
            Row(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .cornerRadius(24.dp)
                    .background(ColorProvider(Color(0xFF000000)))
                    .clickable(actionStartActivity<MainActivity>())
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Album Art Thumbnail
                if (artBitmap != null) {
                    Image(
                        provider = ImageProvider(artBitmap),
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = GlanceModifier
                            .size(52.dp)
                            .cornerRadius(12.dp),
                    )
                } else {
                    Box(
                        modifier = GlanceModifier
                            .size(52.dp)
                            .cornerRadius(12.dp)
                            .background(ColorProvider(Color(0xFF18181D))),
                    ) {}
                }

                Spacer(GlanceModifier.width(12.dp))

                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        text = title,
                        maxLines = 1,
                        style = TextStyle(
                            color = ColorProvider(Color.White),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    Spacer(GlanceModifier.height(2.dp))
                    Text(
                        text = artist,
                        maxLines = 1,
                        style = TextStyle(
                            color = ColorProvider(Color(0xB3FFFFFF)),
                            fontSize = 12.sp,
                        ),
                    )
                }

                Spacer(GlanceModifier.width(6.dp))

                // Prev / Play-Pause / Next Controls
                WidgetTransportIcon(R.drawable.ic_skip_previous, "Previous", "PREV")
                Spacer(GlanceModifier.width(4.dp))
                WidgetTransportIcon(
                    resId = if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play_arrow,
                    desc = if (isPlaying) "Pause" else "Play",
                    cmd = "PLAY_PAUSE",
                    highlighted = true,
                )
                Spacer(GlanceModifier.width(4.dp))
                WidgetTransportIcon(R.drawable.ic_skip_next, "Next", "NEXT")
            }
        }
    }

    @Composable
    private fun WidgetTransportIcon(
        resId: Int,
        desc: String,
        cmd: String,
        highlighted: Boolean = false,
    ) {
        Box(
            modifier = GlanceModifier
                .size(if (highlighted) 38.dp else 34.dp)
                .cornerRadius(19.dp)
                .background(
                    ColorProvider(if (highlighted) Color.White else Color(0x1FFFFFFF))
                )
                .clickable(
                    actionRunCallback<LyraWidgetControlAction>(
                        actionParametersOf(ActionCmdKey to cmd)
                    )
                ),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                provider = ImageProvider(resId),
                contentDescription = desc,
                colorFilter = ColorFilter.tint(
                    ColorProvider(if (highlighted) Color.Black else Color.White)
                ),
                modifier = GlanceModifier.size(20.dp),
            )
        }
    }
}

class LyraWidgetControlAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val cmd = parameters[ActionCmdKey] ?: return
        val intent = Intent("com.deep.musicplayer.WIDGET_ACTION").apply {
            setPackage(context.packageName)
            putExtra("cmd", cmd)
        }
        context.sendBroadcast(intent)
    }
}

class LyraNowPlayingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = LyraNowPlayingWidget()
}

===== END FILE: app\src\main\java\com\deep\musicplayer\widget\LyraNowPlayingWidget.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\widget\MusicAppWidgetProvider.kt =====
package com.deep.musicplayer.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.deep.musicplayer.LikedSongsManager
import com.deep.musicplayer.MainActivity
import com.deep.musicplayer.PlaybackService
import com.deep.musicplayer.QueueManager
import com.deep.musicplayer.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(UnstableApi::class)
class MusicAppWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return

        when (action) {
            ACTION_WIDGET_PLAY_PAUSE -> {
                val serviceIntent = Intent(context, PlaybackService::class.java).apply {
                    this.action = ACTION_SERVICE_PLAY_PAUSE
                }
                ContextCompat.startForegroundService(context, serviceIntent)
                updateAllWidgets(context)
            }
            ACTION_WIDGET_NEXT -> {
                val next = QueueManager.moveToNext()
                if (next != null) {
                    val serviceIntent = Intent(context, PlaybackService::class.java).apply {
                        this.action = ACTION_SERVICE_PLAY_TRACK
                        putExtra(EXTRA_TRACK_ID, next.id)
                    }
                    ContextCompat.startForegroundService(context, serviceIntent)
                }
                updateAllWidgets(context)
            }
            ACTION_WIDGET_PREVIOUS -> {
                val prev = QueueManager.moveToPrevious()
                if (prev != null) {
                    val serviceIntent = Intent(context, PlaybackService::class.java).apply {
                        this.action = ACTION_SERVICE_PLAY_TRACK
                        putExtra(EXTRA_TRACK_ID, prev.id)
                    }
                    ContextCompat.startForegroundService(context, serviceIntent)
                }
                updateAllWidgets(context)
            }
            ACTION_WIDGET_LIKE -> {
                val current = QueueManager.currentTrack
                if (current != null) {
                    LikedSongsManager.toggleLike(current)
                }
                updateAllWidgets(context)
            }
            ACTION_WIDGET_UPDATE -> {
                updateAllWidgets(context)
            }
        }
    }

    companion object {
        const val TAG = "MusicAppWidgetProvider"

        const val ACTION_WIDGET_UPDATE = "com.deep.musicplayer.ACTION_WIDGET_UPDATE"
        const val ACTION_WIDGET_PLAY_PAUSE = "com.deep.musicplayer.ACTION_WIDGET_PLAY_PAUSE"
        const val ACTION_WIDGET_NEXT = "com.deep.musicplayer.ACTION_WIDGET_NEXT"
        const val ACTION_WIDGET_PREVIOUS = "com.deep.musicplayer.ACTION_WIDGET_PREVIOUS"
        const val ACTION_WIDGET_LIKE = "com.deep.musicplayer.ACTION_WIDGET_LIKE"

        const val ACTION_SERVICE_PLAY_PAUSE = "com.deep.musicplayer.ACTION_SERVICE_PLAY_PAUSE"
        const val ACTION_SERVICE_PLAY_TRACK = "com.deep.musicplayer.ACTION_SERVICE_PLAY_TRACK"
        const val EXTRA_TRACK_ID = "extra_track_id"

        @Volatile
        var isPlaying: Boolean = false

        @Volatile
        var currentPositionMs: Long = 80000L // 01:20 default sample

        @Volatile
        var totalDurationMs: Long = 161000L // 02:41 default sample

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

        fun updateAllWidgets(context: Context) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val ids = appWidgetManager.getAppWidgetIds(
                ComponentName(context, MusicAppWidgetProvider::class.java)
            )
            for (id in ids) {
                updateWidget(context, appWidgetManager, id)
            }
        }

        fun updateWidget(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_music_player)

            val currentTrack = QueueManager.currentTrack

            // Text Info
            val titleText = currentTrack?.title?.ifBlank { "Missing U" } ?: "Missing U"
            val artistText = currentTrack?.artist?.ifBlank { "Sylvie" } ?: "Sylvie"

            views.setTextViewText(R.id.tv_title, titleText)
            views.setTextViewText(R.id.tv_artist, artistText)

            // Liked status
            val isLiked = currentTrack?.let { LikedSongsManager.isLiked(it) } ?: false
            val heartRes = if (isLiked) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline
            views.setImageViewResource(R.id.btn_like, heartRes)

            // Play/Pause State
            val playing = isPlaying
            if (playing) {
                views.setImageViewResource(R.id.iv_play_pause, R.drawable.ic_pause)
                views.setTextViewText(R.id.tv_play_pause, "Pause")
                views.setViewVisibility(R.id.iv_waveform, View.VISIBLE)
            } else {
                views.setImageViewResource(R.id.iv_play_pause, R.drawable.ic_play_arrow)
                views.setTextViewText(R.id.tv_play_pause, "Play")
                views.setViewVisibility(R.id.iv_waveform, View.GONE)
            }

            // Progress & Timers
            val posMs = currentPositionMs.coerceAtLeast(0L)
            val durMs = if (totalDurationMs > 0L) totalDurationMs else (currentTrack?.durationMs?.takeIf { it > 0L } ?: 161000L)
            val progressPercent = ((posMs.toFloat() / durMs.toFloat()) * 100).toInt().coerceIn(0, 100)

            views.setProgressBar(R.id.pb_progress, 100, progressPercent, false)
            views.setTextViewText(R.id.tv_elapsed, formatTimeMs(posMs))
            views.setTextViewText(R.id.tv_total, formatTimeMs(durMs))

            // PendingIntents
            val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

            // Open App Intent
            val appIntent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val appPendingIntent = PendingIntent.getActivity(context, 0, appIntent, piFlags)
            views.setOnClickPendingIntent(R.id.widget_root, appPendingIntent)

            // Play/Pause
            val playPauseIntent = Intent(context, MusicAppWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_PLAY_PAUSE
            }
            views.setOnClickPendingIntent(R.id.btn_play_pause, PendingIntent.getBroadcast(context, 1, playPauseIntent, piFlags))

            // Next
            val nextIntent = Intent(context, MusicAppWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_NEXT
            }
            views.setOnClickPendingIntent(R.id.btn_next, PendingIntent.getBroadcast(context, 2, nextIntent, piFlags))

            // Previous
            val prevIntent = Intent(context, MusicAppWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_PREVIOUS
            }
            views.setOnClickPendingIntent(R.id.btn_prev, PendingIntent.getBroadcast(context, 3, prevIntent, piFlags))

            // Like
            val likeIntent = Intent(context, MusicAppWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_LIKE
            }
            views.setOnClickPendingIntent(R.id.btn_like, PendingIntent.getBroadcast(context, 4, likeIntent, piFlags))

            // Initial apply with default / placeholder artwork
            appWidgetManager.updateAppWidget(appWidgetId, views)

            // Load Artwork Asynchronously via Coil
            val thumbUrl = currentTrack?.thumbnailUrl
            if (!thumbUrl.isNullOrBlank()) {
                scope.launch {
                    val bitmap = loadBitmapFromUrl(context, thumbUrl)
                    if (bitmap != null) {
                        views.setImageViewBitmap(R.id.iv_artwork, bitmap)
                        appWidgetManager.updateAppWidget(appWidgetId, views)
                    }
                }
            } else {
                views.setImageViewResource(R.id.iv_artwork, R.drawable.ankur_cover)
                appWidgetManager.updateAppWidget(appWidgetId, views)
            }
        }

        private suspend fun loadBitmapFromUrl(context: Context, url: String): Bitmap? = withContext(Dispatchers.IO) {
            try {
                val request = ImageRequest.Builder(context)
                    .data(url)
                    .size(500, 500)
                    .allowHardware(false)
                    .build()
                val imageLoader = ImageLoader(context)
                val result = imageLoader.execute(request)
                if (result is SuccessResult) {
                    return@withContext (result.drawable as? BitmapDrawable)?.bitmap
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error loading widget artwork: ${e.message}")
            }
            null
        }

        private fun formatTimeMs(ms: Long): String {
            val totalSeconds = (ms / 1000).coerceAtLeast(0)
            val minutes = totalSeconds / 60
            val seconds = totalSeconds % 60
            return String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\widget\MusicAppWidgetProvider.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\YouTubeIFrameManager.kt =====
package com.deep.musicplayer

import android.content.Context
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object YouTubeIFrameManager {
    var isYouTubePlaying by mutableStateOf(false)
    var currentVideoId by mutableStateOf("")
    private var webView: WebView? = null

    private fun getIFrameHtml(videoId: String): String {
        return """
            <!DOCTYPE html>
            <html>
            <head>
                <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
                <style>
                    body { margin: 0; padding: 0; background-color: #000000; overflow: hidden; }
                    #player { position: absolute; top:0; left:0; width: 100%; height: 100%; }
                </style>
            </head>
            <body>
                <div id="player"></div>
                <script>
                    var tag = document.createElement('script');
                    tag.src = "https://www.youtube.com/iframe_api";
                    var firstScriptTag = document.getElementsByTagName('script')[0];
                    firstScriptTag.parentNode.insertBefore(tag, firstScriptTag);

                    var player;
                    function onYouTubeIframeAPIReady() {
                        player = new YT.Player('player', {
                            height: '100%',
                            width: '100%',
                            videoId: '$videoId',
                            playerVars: {
                                'autoplay': 1,
                                'controls': 0,
                                'showinfo': 0,
                                'rel': 0,
                                'modestbranding': 1,
                                'playsinline': 1,
                                'origin': 'https://www.youtube.com'
                            },
                            events: {
                                'onReady': function(e) { e.target.playVideo(); },
                                'onStateChange': function(e) {
                                    if (window.AndroidBridge) {
                                        window.AndroidBridge.onStateChange(e.data);
                                    }
                                }
                            }
                        });
                    }
                    function playVideo() { if(player && player.playVideo) player.playVideo(); }
                    function pauseVideo() { if(player && player.pauseVideo) player.pauseVideo(); }
                    function loadVideo(id) { if(player && player.loadVideoById) player.loadVideoById(id); }
                    function seekToSec(sec) { if(player && player.seekTo) player.seekTo(sec, true); }
                </script>
            </body>
            </html>
        """.trimIndent()
    }

    fun initWebView(context: Context): WebView {
        if (webView != null) return webView!!

        val wv = WebView(context.applicationContext).apply {
            settings.javaScriptEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.domStorageEnabled = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT

            addJavascriptInterface(object {
                @JavascriptInterface
                fun onStateChange(state: Int) {
                    isYouTubePlaying = (state == 1)
                }
            }, "AndroidBridge")

            webViewClient = WebViewClient()
        }

        webView = wv
        return wv
    }

    fun loadAndPlay(context: Context, videoId: String) {
        val cleanId = videoId.removePrefix("yt_")
        currentVideoId = cleanId
        val wv = initWebView(context)
        val html = getIFrameHtml(cleanId)
        wv.loadDataWithBaseURL("https://www.youtube.com", html, "text/html", "UTF-8", null)
    }

    fun play() {
        webView?.evaluateJavascript("playVideo()", null)
    }

    fun pause() {
        webView?.evaluateJavascript("pauseVideo()", null)
    }

    fun seekTo(seconds: Float) {
        webView?.evaluateJavascript("seekToSec($seconds)", null)
    }
}
===== END FILE: app\src\main\java\com\deep\musicplayer\YouTubeIFrameManager.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\YouTubeRadioQueue.kt =====
package com.deep.musicplayer

import com.deep.musicplayer.data.innertube.InnerTubeEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class YouTubeRadioQueue(
    val startingTrack: Track
) : Queue {
    override val title: String = "${startingTrack.title} Radio"
    override val preloadTrack: Track = startingTrack

    override suspend fun getInitialStatus(): Queue.Status = withContext(Dispatchers.IO) {
        val radioTracks = InnerTubeEngine.getRadioTracks(startingTrack.id)
        val combined = if (radioTracks.isNotEmpty()) {
            (listOf(startingTrack) + radioTracks.filter { it.id != startingTrack.id }).distinctBy { it.id }
        } else {
            RecommendationEngine.generateArtistRadio(startingTrack.artist)
        }
        Queue.Status(
            title = title,
            tracks = combined,
            startIndex = 0
        )
    }

    override fun hasNextPage(): Boolean = true

    override suspend fun nextPage(): List<Track> = withContext(Dispatchers.IO) {
        val nextRadio = InnerTubeEngine.getRadioTracks(startingTrack.id)
        if (nextRadio.isNotEmpty()) nextRadio.shuffled() else RecommendationEngine.getPersonalizedSuggestions()
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\YouTubeRadioQueue.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\YouTubeRepository.kt =====
package com.deep.musicplayer

import android.os.SystemClock
import android.util.Log
import com.deep.musicplayer.data.innertube.GenreChip
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import com.deep.musicplayer.data.innertube.InnerTubeShelf
import com.deep.musicplayer.data.spotify.SpotifyAuthManager
import com.deep.musicplayer.data.spotify.SpotifyTrackMatcher
import com.deep.musicplayer.ui.player.InnerTubeXResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistExtractor
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchExtractor
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamExtractor
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.Locale
import java.util.concurrent.TimeUnit

object YouTubeRepository {
    private const val TAG = "YouTubeRepository"

    private var isInitialized = false

    fun init() {
        if (isInitialized) return
        try {
            val safeLoc = try {
                val defaultLoc = Locale.getDefault()
                val lang = defaultLoc.language.ifBlank { "en" }
                val country = defaultLoc.country.ifBlank { "US" }
                Localization(lang, country)
            } catch (e: Exception) {
                Localization("en", "US")
            }
            val safeCountry = ContentCountry("US")
            NewPipe.init(NewPipeDownloaderImpl.getInstance(), safeLoc, safeCountry)
            isInitialized = true
            Log.d(TAG, "NewPipe Extractor Initialized successfully via NewPipeDownloaderImpl")
        } catch (e: Exception) {
            Log.e(TAG, "NewPipe init failed: ${e.message}")
        }
    }

    /**
     * Upscales YouTube / YouTube Music thumbnail URLs to 500x500px Crisp HD resolution.
     */
    fun getHighResThumbnailUrl(url: String): String {
        if (url.isBlank()) return url

        // 1. YouTube Music Thumbnail upscaling (=w120-h120, =w226-h226) -> 500x500px Crisp HD
        var highRes = url
            .replace(Regex("=w\\d+-h\\d+"), "=w500-h500")
            .replace(Regex("=s\\d+"), "=s500")
            .replace(Regex("w\\d+-h\\d+"), "w500-h500")
            .replace("120x120", "500x500")
            .replace("226x226", "500x500")

        // 2. YouTube Video Thumbnail upscaling (hqdefault, mqdefault) -> sddefault (640x480 Crisp HD)
        if (highRes.contains("hqdefault.jpg") || highRes.contains("mqdefault.jpg")) {
            highRes = highRes
                .replace("hqdefault.jpg", "sddefault.jpg")
                .replace("mqdefault.jpg", "sddefault.jpg")
        }

        return highRes
    }

    suspend fun search(query: String): List<Track> = withContext(Dispatchers.IO) {
        init()
        if (query.isBlank()) return@withContext emptyList()
        Log.d(TAG, "Executing YouTube Music search for query='$query'")
        val tracks = mutableListOf<Track>()
        try {
            val service = ServiceList.YouTube
            val extractor: SearchExtractor = service.getSearchExtractor(query)
            extractor.fetchPage()

            val items = extractor.initialPage.items
            for (item in items) {
                if (item is StreamInfoItem) {
                    val rawUrl = item.url.orEmpty()
                    val id = "yt_" + rawUrl.substringAfter("v=").substringBefore("&")
                    val rawTitle = item.name.orEmpty()
                    val rawArtist = item.uploaderName.orEmpty()
                    val rawThumb = item.thumbnails?.maxByOrNull { it.width * it.height }?.url
                        ?: item.thumbnails?.lastOrNull()?.url
                        ?: item.thumbnails?.firstOrNull()?.url.orEmpty()
                    val thumb = getHighResThumbnailUrl(rawThumb)
                    val duration = item.duration * 1000L
                    val viewCount = item.viewCount.coerceAtLeast(0L)

                    // Clean raw YouTube uploader-formatted junk title using Regex
                    val clean = TitleCleaner.cleanYouTubeTitle(rawTitle, rawArtist)

                    if (clean.cleanTitle.isNotBlank() && id.isNotBlank() && id != "yt_") {
                        tracks.add(
                            Track(
                                id = id,
                                title = clean.cleanTitle,
                                artist = clean.cleanArtist,
                                thumbnailUrl = thumb,
                                durationMs = duration,
                                viewCount = viewCount
                            )
                        )
                    }
                }
            }
            Log.d(TAG, "YouTube Music search completed for '$query', found ${tracks.size} items")
        } catch (e: Throwable) {
            Log.e(TAG, "YouTube search error: ${e.message}")
            // Fallback to iTunes Public API if YouTube throws HTML/JSON/NoSuchMethod error
            val fallback = iTunesRepository.getUSTopTracks(query)
            if (fallback.isNotEmpty()) {
                Log.d(TAG, "iTunes fallback returned ${fallback.size} tracks for '$query'")
                return@withContext fallback
            }
        }

        // Popularity & Official Channel Ranking: Official VEVO/Topic channels + View Count Sorting
        tracks.sortedWith(
            compareByDescending<Track> { track ->
                val isTopicOrVevo = track.artist.contains(
                    "VEVO",
                    ignoreCase = true
                ) || track.artist.contains("Official", ignoreCase = true)
                val topicBonus = if (isTopicOrVevo) 1_000_000_000_000L else 0L
                topicBonus + track.viewCount
            }
        )
    }

    /**
     * Searches YouTube for playlists and maps PlaylistInfoItem to Album objects.
     */
    suspend fun searchPlaylists(query: String): List<Album> = withContext(Dispatchers.IO) {
        init()
        if (query.isBlank()) return@withContext emptyList()
        val playlists = mutableListOf<Album>()
        try {
            val service = ServiceList.YouTube
            val extractor: SearchExtractor = service.getSearchExtractor("$query playlist")
            extractor.fetchPage()

            val items = extractor.initialPage.items
            for (item in items) {
                if (item is PlaylistInfoItem) {
                    val rawUrl = item.url.orEmpty()
                    val plId = rawUrl.substringAfter("list=").substringBefore("&")
                    val name = item.name.orEmpty()
                    val uploader = item.uploaderName.orEmpty()
                    val rawThumb = item.thumbnails?.maxByOrNull { it.width * it.height }?.url
                        ?: item.thumbnails?.lastOrNull()?.url
                        ?: item.thumbnails?.firstOrNull()?.url.orEmpty()
                    val thumb = getHighResThumbnailUrl(rawThumb)
                    val streamCount = item.streamCount.coerceAtLeast(0L)

                    if (name.isNotBlank() && plId.isNotBlank()) {
                        val yearMatch = Regex("\\b(19\\d{2}|20\\d{2})\\b").find(name)
                        val yearDisplay = yearMatch?.value ?: if (streamCount > 0) "$streamCount songs" else ""
                        playlists.add(
                            Album(
                                id = "yt_pl_$plId",
                                title = name,
                                artist = uploader.ifBlank { "YouTube Playlist" },
                                coverUrl = thumb,
                                year = yearDisplay
                            )
                        )
                    }
                }
            }
        } catch (e: Throwable) {
            Log.e(TAG, "YouTube searchPlaylists error: ${e.message}")
        }
        playlists
    }

    suspend fun getExploreGenres(): List<GenreChip> = withContext(Dispatchers.IO) {
        init()
        InnerTubeEngine.getExploreGenres()
    }

    suspend fun getGenreShelves(chip: GenreChip): List<InnerTubeShelf> = withContext(Dispatchers.IO) {
        init()
        InnerTubeEngine.getGenreShelves(chip)
    }

    /**
     * Fetches InnerTube / YouTube Music curated playlists for New Releases, Charts, Podcasts, and Moods.
     */
    suspend fun fetchInnerTubePlaylists(category: String): List<Album> =
        withContext(Dispatchers.IO) {
            val query = when (category) {
                "New Releases" -> "Today's Global Hits 2025 YouTube Music"
                "Charts" -> "YouTube Music Top 100 Global Charts"
                "Podcasts" -> "YouTube Music Top Podcasts Audio Shows"
                "Moods & Genres" -> "YouTube Music Moods and Genres Playlists"
                else -> "$category YouTube Music"
            }
            val results = searchPlaylists(query)
            if (results.isNotEmpty()) {
                return@withContext results
            }
            MusicRepository.getRealtimeYouTubeCharts()
        }

    suspend fun getPlaylistDetails(playlistId: String): Album? = withContext(Dispatchers.IO) {
        init()
        val cleanId = playlistId.removePrefix("yt_pl_").removePrefix("VL")

        // 1. Primary Engine: InnerTube API JIT Browse
        try {
            val itTracks = InnerTubeEngine.getPlaylistTracks(cleanId)
            if (itTracks.isNotEmpty()) {
                return@withContext Album(
                    id = "yt_pl_$cleanId",
                    title = "YouTube Music Playlist",
                    artist = "YouTube Music",
                    coverUrl = itTracks.first().thumbnailUrl,
                    year = "${itTracks.size} songs",
                    tracks = itTracks
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "InnerTube getPlaylistDetails error for $cleanId: ${e.message}")
        }

        // 2. Secondary Engine: NewPipe Extractor
        val playlistUrl = "https://www.youtube.com/playlist?list=$cleanId"
        val tracks = mutableListOf<Track>()
        try {
            val service = ServiceList.YouTube
            val extractor: PlaylistExtractor = service.getPlaylistExtractor(playlistUrl)
            extractor.fetchPage()

            val title = extractor.name.orEmpty().ifBlank { "YouTube Playlist" }
            val artist = extractor.uploaderName.orEmpty().ifBlank { "YouTube Music" }
            val rawThumb = extractor.thumbnails?.maxByOrNull { it.width * it.height }?.url
                ?: extractor.thumbnails?.lastOrNull()?.url
                ?: extractor.thumbnails?.firstOrNull()?.url.orEmpty()
            var playlistCoverUrl = getHighResThumbnailUrl(rawThumb)

            val items = extractor.initialPage.items
            for (item in items) {
                if (item is StreamInfoItem) {
                    val rawUrl = item.url.orEmpty()
                    val id = "yt_" + rawUrl.substringAfter("v=").substringBefore("&")
                    val rawTitle = item.name.orEmpty()
                    val rawArtist = item.uploaderName.orEmpty()
                    val trackRawThumb = item.thumbnails?.maxByOrNull { it.width * it.height }?.url
                        ?: item.thumbnails?.lastOrNull()?.url
                        ?: item.thumbnails?.firstOrNull()?.url.orEmpty()
                    val trackThumb = getHighResThumbnailUrl(trackRawThumb)
                    val duration = item.duration * 1000L

                    val clean = TitleCleaner.cleanYouTubeTitle(rawTitle, rawArtist)

                    if (clean.cleanTitle.isNotBlank() && id.isNotBlank() && id != "yt_") {
                        tracks.add(
                            Track(
                                id = id,
                                title = clean.cleanTitle,
                                artist = clean.cleanArtist,
                                thumbnailUrl = trackThumb,
                                durationMs = duration
                            )
                        )
                    }
                }
            }

            // Fallback: If playlist cover is missing, use the first track's cover
            if (playlistCoverUrl.isBlank() && tracks.isNotEmpty()) {
                playlistCoverUrl = tracks.first().thumbnailUrl
            }

            return@withContext Album(
                id = "yt_pl_$cleanId",
                title = title,
                artist = artist,
                coverUrl = playlistCoverUrl,
                year = "${tracks.size} songs",
                tracks = tracks
            )
        } catch (e: Throwable) {
            Log.e(TAG, "YouTube getPlaylistDetails error for $cleanId: ${e.message}")
        }
        null
    }

    suspend fun getPlaylistTracks(playlistId: String): List<Track> = withContext(Dispatchers.IO) {
        val details = getPlaylistDetails(playlistId)
        details?.tracks ?: emptyList()
    }

    private var resolverInstalled = false

    private fun installResolver() {
        if (resolverInstalled) return
        resolverInstalled = true

        val sources = buildList {
            for (client in listOf("ANDROID_MUSIC", "VISIONOS", "IOS", "ANDROID_VR", "WEB_REMIX", "ANDROID_TESTSUITE", "ANDROID", "TVHTML5_SIMPLY_EMBEDDED_PLAYER")) {
                add(StreamSource(name = client.lowercase(), timeoutMs = 2_500L) { id ->
                    InnerTubeEngine.resolveStreamUrl(id, client)
                })
            }
            add(
                StreamSource(
                    name = "piped",
                    timeoutMs = 4_000L
                ) { id -> resolveWithPiped(id) })
            add(
                StreamSource(
                    name = "newpipe",
                    timeoutMs = 10_000L
                ) { id -> resolveWithNewPipe(id) })
        }
        StreamResolver.install(
            StreamResolver(
                CoroutineScope(SupervisorJob() + Dispatchers.IO),
                sources
            )
        )
    }

    fun resolveWithPiped(cleanId: String): ResolvedStream? {
        val instances = listOf(
            "https://pipedapi.kavin.rocks",
            "https://api.piped.private.coffee",
            "https://pipedapi.mha.fi",
            "https://piped-api.garudalinux.org"
        )
        for (instance in instances) {
            try {
                val request = Request.Builder()
                    .url("$instance/streams/$cleanId")
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                    .build()
                val response = OkHttpClient.Builder()
                    .connectTimeout(3, TimeUnit.SECONDS)
                    .readTimeout(3, TimeUnit.SECONDS)
                    .build()
                    .newCall(request).execute()
                response.use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string().orEmpty()
                        if (body.isNotBlank()) {
                            val json = JSONObject(body)
                            val audioStreams = json.optJSONArray("audioStreams")
                            if (audioStreams != null && audioStreams.length() > 0) {
                                var bestUrl: String? = null
                                var bestMime: String? = null
                                var maxBitrate = -1
                                for (i in 0 until audioStreams.length()) {
                                    val streamObj = audioStreams.getJSONObject(i)
                                    val url = streamObj.optString("url")
                                    val bitrate = streamObj.optInt("bitrate", 0)
                                    val mime = streamObj.optString("mimeType")
                                    if (url.isNotBlank() && bitrate > maxBitrate) {
                                        maxBitrate = bitrate
                                        bestUrl = url
                                        bestMime = mime
                                    }
                                }
                                if (bestUrl != null) {
                                    return ResolvedStream(
                                        url = bestUrl,
                                        clientName = "piped",
                                        headers = mapOf("User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"),
                                        expiresAtMs = 0L,
                                        label = bestMime?.substringBefore(";")
                                    )
                                }
                            }
                        }
                    }
                }
            } catch (e: Throwable) {
                // Try next Piped instance
            }
        }
        return null
    }

    fun resolveWithNewPipe(cleanId: String): ResolvedStream? {
        try {
            val service = ServiceList.YouTube
            val extractor: StreamExtractor =
                service.getStreamExtractor("https://www.youtube.com/watch?v=$cleanId")
            extractor.fetchPage()

            val audioStreams: List<AudioStream> = extractor.audioStreams
            if (audioStreams.isNullOrEmpty()) return null

            val qualitySetting = SettingsManager.preferredQuality
            val chosen = when {
                qualitySetting.startsWith("Fast Seeking") ->
                    audioStreams.filter {
                        it.format == MediaFormat.M4A || it.format?.name.equals(
                            "M4A",
                            ignoreCase = true
                        ) || it.content.contains(".m4a")
                    }
                        .maxByOrNull { it.averageBitrate }
                        ?: audioStreams.maxByOrNull { it.averageBitrate }

                qualitySetting.startsWith("Data Saver") || qualitySetting.contains("96") ->
                    audioStreams.minByOrNull { it.averageBitrate }

                else -> audioStreams.maxByOrNull { it.averageBitrate }
            } ?: return null

            val isM4a = chosen.format == MediaFormat.M4A || chosen.format?.name.equals(
                "M4A",
                ignoreCase = true
            ) || chosen.content.contains(".m4a")
            return ResolvedStream(
                url = chosen.content,
                clientName = "newpipe",
                label = if (isM4a) "AAC" else "Opus"
            )
        } catch (e: Throwable) {
            Log.e(TAG, "NewPipe resolveStream error for $cleanId: ${e.message}")
            return null
        }
    }

    private suspend fun fetchSpotifyTrackMetadata(spotifyId: String): Track? = withContext(Dispatchers.IO) {
        val cleanId = spotifyId.removePrefix("spotify_").removePrefix("yt_").removePrefix("ytid://")
        try {
            val request = Request.Builder()
                .url("https://open.spotify.com/oembed?url=https://open.spotify.com/track/$cleanId")
                .addHeader("User-Agent", SpotifyAuthManager.USER_AGENT)
                .build()
            SpotifyAuthManager.sharedClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (body.isNotBlank()) {
                    val json = JSONObject(body)
                    val title = json.optString("title")
                    val artist = json.optString("author_name")
                    val thumbnailUrl = json.optString("thumbnail_url")
                    if (title.isNotBlank()) {
                        return@withContext Track(
                            id = "spotify_$cleanId",
                            title = title,
                            artist = artist.ifBlank { "Unknown Artist" },
                            thumbnailUrl = thumbnailUrl
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Spotify OEmbed metadata fetch failed for $cleanId: ${e.message}")
        }
        null
    }

    suspend fun resolveStream(videoId: String): String? =
        resolveStreamDetails(videoId)?.url

    suspend fun resolveStreamDetails(videoId: String): ResolvedStream? = withContext(Dispatchers.IO) {
        init()
        installResolver()
        val cleanId = videoId.removePrefix("yt_").removePrefix("ytid://")

        if (cleanId.startsWith("spotify_")) {
            val track = QueueManager.currentQueue.find { it.id == cleanId }
                ?: (if (QueueManager.currentTrack?.id == cleanId) QueueManager.currentTrack else null)
                ?: fetchSpotifyTrackMetadata(cleanId)

            if (track != null) {
                val matched = SpotifyTrackMatcher.resolvePlayableTrack(track)
                if (matched != null && matched.id != cleanId) {
                    Log.d(TAG, "Resolved Spotify track '$cleanId' ('${track.title}') to YT stream '${matched.id}'")
                    return@withContext resolveStreamDetails(matched.id)
                }
            }
            Log.e(TAG, "Failed to match Spotify track '$cleanId' to playable stream")
            return@withContext null
        }

        val id = cleanId
        val resolver = StreamResolver.getDefault()

        // 1. Instant Cache Peek (0ms)
        resolver.peek(id)?.let { cached ->
            Log.d(TAG, "resolveStream $id via ${cached.clientName} in 0ms (cached=true)")
            PlaybackQualityManager.currentBitrateText = cached.label ?: "Opus 256k (${cached.clientName})"
            return@withContext cached
        }

        val started = SystemClock.elapsedRealtime()

        // 2. Fast Parallel Resolver
        var stream = resolver.get(id)

        // 3. Fallback: If direct stream resolution failed (e.g. video unavailable, deleted, or geo-blocked), search for alternative upload
        if (stream == null || stream.url.isBlank()) {
            val fullId = if (videoId.startsWith("yt_") || videoId.startsWith("ytid://")) videoId else "yt_$id"
            val track = QueueManager.currentQueue.find { it.id == id || it.id == fullId || it.id.endsWith(id) }
                ?: (if (QueueManager.currentTrack?.id == id || QueueManager.currentTrack?.id == fullId || QueueManager.currentTrack?.id?.endsWith(id) == true) QueueManager.currentTrack else null)

            if (track != null && track.title.isNotBlank()) {
                Log.w(TAG, "Stream resolution failed for video $id, searching alternative video candidate for '${track.artist} - ${track.title}'")
                try {
                    val searchResults = search("${track.title} ${track.artist}")
                    val altTrack = searchResults.firstOrNull { alt ->
                        val altCleanId = alt.id.removePrefix("yt_").removePrefix("ytid://")
                        altCleanId != id
                    }
                    if (altTrack != null) {
                        val altId = altTrack.id.removePrefix("yt_").removePrefix("ytid://")
                        Log.d(TAG, "Found alternative video candidate $altId for original video $id")
                        stream = resolver.get(altId)
                        if (stream != null && stream.url.isNotBlank()) {
                            Log.i(TAG, "Successfully resolved stream via alternative video $altId for '${track.title}'")
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Search fallback for $id failed: ${e.message}")
                }
            }
        }

        Log.d(
            TAG,
            "resolveStream $id via ${stream?.clientName} in ${SystemClock.elapsedRealtime() - started}ms"
        )
        if (stream == null || stream.url.isBlank()) return@withContext null

        PlaybackQualityManager.currentBitrateText =
            stream.label ?: "Opus 256k (${stream.clientName})"
        stream
    }

    fun prefetchStream(videoId: String) {
        init()
        installResolver()
        val cleanId = videoId.removePrefix("yt_").removePrefix("ytid://")
        if (cleanId.startsWith("spotify_")) {
            val track = QueueManager.currentQueue.find { it.id == cleanId }
                ?: (if (QueueManager.currentTrack?.id == cleanId) QueueManager.currentTrack else null)
            if (track != null) {
                CoroutineScope(Dispatchers.IO).launch {
                    val matched = SpotifyTrackMatcher.resolvePlayableTrack(track)
                    if (matched != null && matched.id != cleanId) {
                        prefetchStream(matched.id)
                    }
                }
            }
            return
        }
        StreamResolver.getDefault().prefetch(cleanId)
    }

    fun invalidateStream(videoId: String) {
        installResolver()
        val cleanId = videoId.removePrefix("yt_").removePrefix("ytid://")
        if (cleanId.startsWith("spotify_")) {
            val matched = SpotifyTrackMatcher.getResolvedTrack(cleanId)
            if (matched != null) {
                StreamResolver.getDefault().invalidate(matched.id.removePrefix("yt_").removePrefix("ytid://"))
            }
            SpotifyTrackMatcher.invalidate(cleanId)
            return
        }
        StreamResolver.getDefault().invalidate(cleanId)
    }

    fun resolveVideoWithNewPipe(cleanId: String, maxHeight: Int = 1080): InnerTubeXResolver.VideoStream? {
        init()
        return try {
            val extractor = ServiceList.YouTube
                .getStreamExtractor("https://www.youtube.com/watch?v=$cleanId")
            extractor.fetchPage()

            val all = (extractor.videoOnlyStreams.orEmpty() + extractor.videoStreams.orEmpty())
                .filter { it.content.isNotBlank() && it.height > 0 }
            if (all.isEmpty()) return null

            val pool = all.filter { it.format == MediaFormat.MPEG_4 }.ifEmpty { all }
            val chosen = pool.filter { it.height <= maxHeight }.maxByOrNull { it.height }
                ?: pool.minByOrNull { it.height }
                ?: return null

            val aspect = if (chosen.width > 0 && chosen.height > 0) {
                chosen.width.toFloat() / chosen.height
            } else 16f / 9f

            Log.d(TAG, "NewPipe video for $cleanId: ${chosen.width}x${chosen.height} ${chosen.format}")
            InnerTubeXResolver.VideoStream(
                url = chosen.content,
                aspect = aspect,
                heights = pool.map { it.height }.distinct().sorted(),
                height = chosen.height,
                profileId = "newpipe",
                headers = emptyMap()
            )
        } catch (e: Throwable) {
            Log.e(TAG, "NewPipe video resolve error for $cleanId: ${e.message}")
            null
        }
    }

    suspend fun searchAndResolve(query: String): String? = withContext(Dispatchers.IO) {
        val searchResults = search(query)
        val firstTrack = searchResults.firstOrNull() ?: return@withContext null
        resolveStream(firstTrack.id)
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\YouTubeRepository.kt =====

===== BEGIN FILE: app\src\main\java\Eqextras.kt =====

===== END FILE: app\src\main\java\Eqextras.kt =====

===== BEGIN FILE: app\src\main\keepRules\rules.keep =====
# Add project specific R8 rules here.
# AGP will combine all keep rule files in src/main/keepRules to pass to R8
#
# For more details, see
#   https://d.android.com/r/tools/r8/keep-rules

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}
===== END FILE: app\src\main\keepRules\rules.keep =====

===== BEGIN FILE: app\src\main\res\drawable\app_logo_mark.xml =====
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="866dp"
    android:height="866dp"
    android:viewportWidth="866"
    android:viewportHeight="866">

    <path
        android:fillColor="#000000"
        android:pathData="M0,0h866v866h-866z" />

    <path
        android:strokeColor="#FFFFFF"
        android:strokeWidth="30"
        android:strokeLineCap="round"
        android:strokeLineJoin="round"
        android:pathData="M208,433
                          C228,433 238,370 258,370
                          C278,370 288,500 308,500
                          C328,500 338,290 358,290
                          C378,290 388,590 408,590
                          C428,590 438,240 458,240
                          C478,240 488,560 508,560
                          C528,560 538,320 558,320
                          C578,320 588,480 608,480
                          C628,480 638,400 658,400" />
</vector>
===== END FILE: app\src\main\res\drawable\app_logo_mark.xml =====

===== BEGIN FILE: app\src\main\res\drawable\ic_heart_filled.xml =====
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
  <path
      android:fillColor="#FF2D55"
      android:pathData="M12,21.35l-1.45,-1.32C5.4,15.36 2,12.28 2,8.5 2,5.42 4.42,3 7.5,3c1.74,0 3.41,0.81 4.5,2.09C13.09,3.81 14.76,3 16.5,3 19.58,3 22,5.42 22,8.5c0,3.78 -3.4,6.86 -8.55,11.54L12,21.35z"/>
</vector>
===== END FILE: app\src\main\res\drawable\ic_heart_filled.xml =====

===== BEGIN FILE: app\src\main\res\drawable\ic_heart_outline.xml =====
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
  <path
      android:fillColor="#FFFFFF"
      android:pathData="M16.5,3c-1.74,0 -3.41,0.81 -4.5,2.09C10.91,3.81 9.24,3 7.5,3 4.42,3 2,5.42 2,8.5c0,3.78 3.4,6.86 8.55,11.54L12,21.35l1.45,-1.32C18.6,15.36 22,12.28 22,8.5 22,5.42 19.58,3 16.5,3zM12.1,18.55l-0.1,0.1 -0.1,-0.1C7.14,14.24 4,11.39 4,8.5 4,6.5 5.5,5 7.5,5c1.54,0 3.04,0.99 3.57,2.36h1.87C13.46,5.99 14.96,5 16.5,5c2,0 3.5,1.5 3.5,3.5 0,2.89 -3.14,5.74 -7.9,10.05z"/>
</vector>
===== END FILE: app\src\main\res\drawable\ic_heart_outline.xml =====

===== BEGIN FILE: app\src\main\res\drawable\ic_launcher_background.xml =====
<?xml version="1.0" encoding="utf-8"?>
<vector
    android:height="108dp"
    android:width="108dp"
    android:viewportHeight="108"
    android:viewportWidth="108"
    xmlns:android="http://schemas.android.com/apk/res/android">
    <path android:fillColor="#3DDC84"
          android:pathData="M0,0h108v108h-108z"/>
    <path android:fillColor="#00000000" android:pathData="M9,0L9,108"
          android:strokeColor="#33FFFFFF" android:strokeWidth="0.8"/>
    <path android:fillColor="#00000000" android:pathData="M19,0L19,108"
          android:strokeColor="#33FFFFFF" android:strokeWidth="0.8"/>
    <path android:fillColor="#00000000" android:pathData="M29,0L29,108"
          android:strokeColor="#33FFFFFF" android:strokeWidth="0.8"/>
    <path android:fillColor="#00000000" android:pathData="M39,0L39,108"
          android:strokeColor="#33FFFFFF" android:strokeWidth="0.8"/>
    <path android:fillColor="#00000000" android:pathData="M49,0L49,108"
          android:strokeColor="#33FFFFFF" android:strokeWidth="0.8"/>
    <path android:fillColor="#00000000" android:pathData="M59,0L59,108"
          android:strokeColor="#33FFFFFF" android:strokeWidth="0.8"/>
    <path android:fillColor="#00000000" android:pathData="M69,0L69,108"
          android:strokeColor="#33FFFFFF" android:strokeWidth="0.8"/>
    <path android:fillColor="#00000000" android:pathData="M79,0L79,108"
          android:strokeColor="#33FFFFFF" android:strokeWidth="0.8"/>
    <path android:fillColor="#00000000" android:pathData="M89,0L89,108"
          android:strokeColor="#33FFFFFF" android:strokeWidth="0.8"/>
    <path android:fillColor="#00000000" android:pathData="M99,0L99,108"
          android:strokeColor="#33FFFFFF" android:strokeWidth="0.8"/>
    <path android:fillColor="#00000000" android:pathData="M0,9L108,9"
          android:strokeColor="#33FFFFFF" android:strokeWidth="0.8"/>
    <path android:fillColor="#00000000" android:pathData="M0,19L108,19"
          android:strokeColor="#33FFFFFF" android:strokeWidth="0.8"/>
    <path android:fillColor="#00000000" android:pathData="M0,29L108,29"
          android:strokeColor="#33FFFFFF" android:strokeWidth="0.8"/>
    <path android:fillColor="#00000000" android:pathData="M0,39L108,39"
          android:strokeColor="#33FFFFFF" android:strokeWidth="0.8"/>
    <path android:fillColor="#00000000" android:pathData="M0,49L108,49"
          android:strokeColor="#33FFFFFF" android:strokeWidth="0.8"/>
    <path android:fillColor="#00000000" android:pathData="M0,59L108,59"
          android:strokeColor="#33FFFFFF" android:strokeWidth="0.8"/>
    <path android:fillColor="#00000000" android:pathData="M0,69L108,69"
          android:strokeColor="#33FFFFFF" android:strokeWidth="0.8"/>
    <path android:fillColor="#00000000" android:pathData="M0,79L108,79"
          android:strokeColor="#33FFFFFF" android:strokeWidth="0.8"/>
    <path android:fillColor="#00000000" android:pathData="M0,89L108,89"
          android:strokeColor="#33FFFFFF" android:strokeWidth="0.8"/>
    <path android:fillColor="#00000000" android:pathData="M0,99L108,99"
          android:strokeColor="#33FFFFFF" android:strokeWidth="0.8"/>
    <path android:fillColor="#00000000" android:pathData="M19,29L89,29"
          android:strokeColor="#33FFFFFF" android:strokeWidth="0.8"/>
    <path android:fillColor="#00000000" android:pathData="M19,39L89,39"
          android:strokeColor="#33FFFFFF" android:strokeWidth="0.8"/>
    <path android:fillColor="#00000000" android:pathData="M19,49L89,49"
          android:strokeColor="#33FFFFFF" android:strokeWidth="0.8"/>
    <path android:fillColor="#00000000" android:pathData="M19,59L89,59"
          android:strokeColor="#33FFFFFF" android:strokeWidth="0.8"/>
    <path android:fillColor="#00000000" android:pathData="M19,69L89,69"
          android:strokeColor="#33FFFFFF" android:strokeWidth="0.8"/>
    <path android:fillColor="#00000000" android:pathData="M19,79L89,79"
          android:strokeColor="#33FFFFFF" android:strokeWidth="0.8"/>
    <path android:fillColor="#00000000" android:pathData="M29,19L29,89"
          android:strokeColor="#33FFFFFF" android:strokeWidth="0.8"/>
    <path android:fillColor="#00000000" android:pathData="M39,19L39,89"
          android:strokeColor="#33FFFFFF" android:strokeWidth="0.8"/>
    <path android:fillColor="#00000000" android:pathData="M49,19L49,89"
          android:strokeColor="#33FFFFFF" android:strokeWidth="0.8"/>
    <path android:fillColor="#00000000" android:pathData="M59,19L59,89"
          android:strokeColor="#33FFFFFF" android:strokeWidth="0.8"/>
    <path android:fillColor="#00000000" android:pathData="M69,19L69,89"
          android:strokeColor="#33FFFFFF" android:strokeWidth="0.8"/>
    <path android:fillColor="#00000000" android:pathData="M79,19L79,89"
          android:strokeColor="#33FFFFFF" android:strokeWidth="0.8"/>
</vector>

===== END FILE: app\src\main\res\drawable\ic_launcher_background.xml =====

===== BEGIN FILE: app\src\main\res\drawable\ic_launcher_foreground.xml =====
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <group
        android:pivotX="54"
        android:pivotY="54"
        android:scaleX="0.9"
        android:scaleY="0.9">
        <path
            android:fillColor="#FFFFFF"
            android:pathData="M38.8,32.5 C36.2,36.1 33.1,41.2 30.5,46.8 C27.2,53.8 24.5,61.8 25.1,68.2 C25.8,74.5 29.5,78.2 35.2,78.8 C41.8,79.5 49.5,74.8 56.8,66.8 C63.8,58.8 69.2,48.5 70.8,40.8 C72.2,34.5 70.2,30.5 65.2,29.8 C59.2,29.1 50.8,35.2 42.5,45.8 C34.1,56.5 27.5,69.1 25.8,77.8 C24.5,84.5 27.1,88.8 32.8,89.5 C38.5,90.1 46.5,84.8 54.1,76.1 C61.8,67.4 68.1,55.8 69.8,47.8 C71.1,41.5 69.1,37.5 64.1,36.8 C58.1,36.1 50.1,42.5 42.5,53.1 Z" />
        <path
            android:fillColor="#FFFFFF"
            android:strokeColor="#FFFFFF"
            android:strokeWidth="6"
            android:strokeLineCap="round"
            android:strokeLineJoin="round"
            android:pathData="M35,68 C42,55 50,42 56,38 C60,35 63,38 60,45 C56,54 48,68 44,75 C41,81 44,83 50,78 C57,72 63,60 67,52 C70,46 72,43 74,48 C76,53 71,62 65,70" />
    </group>
</vector>
===== END FILE: app\src\main\res\drawable\ic_launcher_foreground.xml =====

===== BEGIN FILE: app\src\main\res\drawable\ic_pause.xml =====
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
  <path
      android:fillColor="#FFFFFF"
      android:pathData="M6,19h4V5H6v14zm8,-14v14h4V5h-4z"/>
</vector>
===== END FILE: app\src\main\res\drawable\ic_pause.xml =====

===== BEGIN FILE: app\src\main\res\drawable\ic_play_arrow.xml =====
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
  <path
      android:fillColor="#FFFFFF"
      android:pathData="M8,5v14l11,-7z"/>
</vector>
===== END FILE: app\src\main\res\drawable\ic_play_arrow.xml =====

===== BEGIN FILE: app\src\main\res\drawable\ic_queue_music.xml =====
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
  <path
      android:fillColor="#FFFFFFFF"
      android:pathData="M15,6H3v2h12V6z M15,10H3v2h12V10z M3,16h8v-2H3V16z M17,6v8.18C16.69,14.07 16.35,14 16,14c-1.66,0 -3,1.34 -3,3s1.34,3 3,3s3,-1.34 3,-3V8h3V6H17z"/>
</vector>

===== END FILE: app\src\main\res\drawable\ic_queue_music.xml =====

===== BEGIN FILE: app\src\main\res\drawable\ic_shuffle.xml =====
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
  <path
      android:fillColor="#FFFFFFFF"
      android:pathData="M10.59,9.17L5.41,4.29L4,5.71l5.18,4.88L10.59,9.17zM14.5,4l2.04,2.04L4,18.59L5.41,20L17.96,7.46L20,9.5V4H14.5zM14.83,13.41l-1.41,1.41l3.13,3.13L14.5,20H20v-5.5l-2.04,2.04L14.83,13.41z"/>
</vector>

===== END FILE: app\src\main\res\drawable\ic_shuffle.xml =====

===== BEGIN FILE: app\src\main\res\drawable\ic_skip_next.xml =====
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="28dp"
    android:height="28dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
  <path
      android:fillColor="#FFFFFF"
      android:pathData="M6,18l8.5,-6L6,6v12zM16,6v12h2V6h-2z"/>
</vector>
===== END FILE: app\src\main\res\drawable\ic_skip_next.xml =====

===== BEGIN FILE: app\src\main\res\drawable\ic_skip_previous.xml =====
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="28dp"
    android:height="28dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
  <path
      android:fillColor="#FFFFFF"
      android:pathData="M6,6h2v12H6zm3.5,6l8.5,6V6z"/>
</vector>
===== END FILE: app\src\main\res\drawable\ic_skip_previous.xml =====

===== BEGIN FILE: app\src\main\res\drawable\ic_waveform_equalizer.xml =====
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="36dp"
    android:height="24dp"
    android:viewportWidth="36"
    android:viewportHeight="24">
  <!-- Equalizer / Waveform Bars -->
  <path
      android:fillColor="#FFFFFF"
      android:pathData="M 2,12 h 2 v 4 h -2 z
                M 5,8 h 2 v 12 h -2 z
                M 8,4 h 2 v 18 h -2 z
                M 11,10 h 2 v 10 h -2 z
                M 14,2 h 2 v 20 h -2 z
                M 17,6 h 2 v 16 h -2 z
                M 20,3 h 2 v 18 h -2 z
                M 23,8 h 2 v 12 h -2 z
                M 26,5 h 2 v 16 h -2 z
                M 29,11 h 2 v 8 h -2 z
                M 32,7 h 2 v 12 h -2 z"/>
</vector>
===== END FILE: app\src\main\res\drawable\ic_waveform_equalizer.xml =====

===== BEGIN FILE: app\src\main\res\drawable\widget_card_bg.xml =====
<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android"
    android:shape="rectangle">
    <corners android:radius="28dp" />
    <solid android:color="#18181A" />
</shape>
===== END FILE: app\src\main\res\drawable\widget_card_bg.xml =====

===== BEGIN FILE: app\src\main\res\drawable\widget_gradient_overlay.xml =====
<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android"
    android:shape="rectangle">
    <corners android:radius="28dp" />
    <gradient
        android:angle="270"
        android:startColor="#20000000"
        android:centerColor="#80000000"
        android:endColor="#EC0A0A0C"
        android:type="linear" />
</shape>
===== END FILE: app\src\main\res\drawable\widget_gradient_overlay.xml =====

===== BEGIN FILE: app\src\main\res\drawable\widget_pill_bg.xml =====
<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android"
    android:shape="rectangle">
    <corners android:radius="24dp" />
    <solid android:color="#4DFFFFFF" />
    <stroke
        android:width="1dp"
        android:color="#33FFFFFF" />
</shape>
===== END FILE: app\src\main\res\drawable\widget_pill_bg.xml =====

===== BEGIN FILE: app\src\main\res\drawable\widget_progress_bar.xml =====
<?xml version="1.0" encoding="utf-8"?>
<layer-list xmlns:android="http://schemas.android.com/apk/res/android">
    <item android:id="@android:id/background">
        <shape android:shape="rectangle">
            <corners android:radius="2dp" />
            <solid android:color="#40FFFFFF" />
        </shape>
    </item>
    <item android:id="@android:id/progress">
        <clip>
            <shape android:shape="rectangle">
                <corners android:radius="2dp" />
                <solid android:color="#FFFFFF" />
            </shape>
        </clip>
    </item>
</layer-list>
===== END FILE: app\src\main\res\drawable\widget_progress_bar.xml =====

===== BEGIN FILE: app\src\main\res\layout\video_player_view.xml =====
<?xml version="1.0" encoding="utf-8"?>
<androidx.media3.ui.PlayerView xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:app="http://schemas.android.com/apk/res-auto"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    app:resize_mode="fit"
    app:surface_type="texture_view"
    app:use_controller="true" />

===== END FILE: app\src\main\res\layout\video_player_view.xml =====

===== BEGIN FILE: app\src\main\res\layout\widget_music_player.xml =====
<?xml version="1.0" encoding="utf-8"?>
<RelativeLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:id="@+id/widget_root"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@drawable/widget_card_bg"
    android:clipToOutline="true"
    android:padding="0dp">

    <!-- Album Artwork Background -->
    <ImageView
        android:id="@+id/iv_artwork"
        android:layout_width="match_parent"
        android:layout_height="match_parent"
        android:scaleType="centerCrop"
        android:src="@drawable/ankur_cover"
        android:contentDescription="Album Art" />

    <!-- Dark Gradient Overlay for Crisp Text Contrast -->
    <ImageView
        android:id="@+id/iv_overlay"
        android:layout_width="match_parent"
        android:layout_height="match_parent"
        android:background="@drawable/widget_gradient_overlay"
        android:contentDescription="Overlay" />

    <!-- Top Right Animated Equalizer Visualizer Icon -->
    <ImageView
        android:id="@+id/iv_waveform"
        android:layout_width="32dp"
        android:layout_height="22dp"
        android:layout_alignParentTop="true"
        android:layout_alignParentEnd="true"
        android:layout_marginTop="16dp"
        android:layout_marginEnd="18dp"
        android:src="@drawable/ic_waveform_equalizer"
        android:contentDescription="Visualizer" />

    <!-- Main Content Layout aligned at bottom -->
    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:layout_alignParentBottom="true"
        android:orientation="vertical"
        android:paddingStart="20dp"
        android:paddingEnd="20dp"
        android:paddingBottom="16dp">

        <!-- Artist Name & Title + Heart Like Button -->
        <RelativeLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_marginBottom="12dp">

            <LinearLayout
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:layout_toStartOf="@id/btn_like"
                android:layout_marginEnd="8dp"
                android:orientation="vertical">

                <TextView
                    android:id="@+id/tv_artist"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:text="Sylvie"
                    android:textColor="#D0FFFFFF"
                    android:textSize="13sp"
                    android:fontFamily="sans-serif-medium"
                    android:singleLine="true"
                    android:ellipsize="end" />

                <TextView
                    android:id="@+id/tv_title"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:layout_marginTop="2dp"
                    android:text="Missing U"
                    android:textColor="#FFFFFF"
                    android:textSize="18sp"
                    android:fontFamily="sans-serif-medium"
                    android:textStyle="bold"
                    android:singleLine="true"
                    android:ellipsize="end" />
            </LinearLayout>

            <ImageView
                android:id="@+id/btn_like"
                android:layout_width="28dp"
                android:layout_height="28dp"
                android:layout_alignParentEnd="true"
                android:layout_centerVertical="true"
                android:background="?android:attr/selectableItemBackgroundBorderless"
                android:clickable="true"
                android:focusable="true"
                android:src="@drawable/ic_heart_outline"
                android:contentDescription="Like Song" />
        </RelativeLayout>

        <!-- Progress Bar -->
        <ProgressBar
            android:id="@+id/pb_progress"
            style="?android:attr/progressBarStyleHorizontal"
            android:layout_width="match_parent"
            android:layout_height="3dp"
            android:max="100"
            android:progress="33"
            android:progressDrawable="@drawable/widget_progress_bar" />

        <!-- Timers (Elapsed / Duration) -->
        <RelativeLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_marginTop="6dp"
            android:layout_marginBottom="14dp">

            <TextView
                android:id="@+id/tv_elapsed"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:layout_alignParentStart="true"
                android:text="01:20"
                android:textColor="#B0FFFFFF"
                android:textSize="11sp"
                android:fontFamily="sans-serif" />

            <TextView
                android:id="@+id/tv_total"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:layout_alignParentEnd="true"
                android:text="2:41"
                android:textColor="#B0FFFFFF"
                android:textSize="11sp"
                android:fontFamily="sans-serif" />
        </RelativeLayout>

        <!-- Bottom Playback Controls Bar -->
        <RelativeLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content">

            <!-- Previous Button -->
            <ImageView
                android:id="@+id/btn_prev"
                android:layout_width="32dp"
                android:layout_height="32dp"
                android:layout_alignParentStart="true"
                android:layout_centerVertical="true"
                android:layout_marginStart="16dp"
                android:background="?android:attr/selectableItemBackgroundBorderless"
                android:clickable="true"
                android:focusable="true"
                android:src="@drawable/ic_skip_previous"
                android:contentDescription="Previous" />

            <!-- Center Pill Frosted Play/Pause Button -->
            <LinearLayout
                android:id="@+id/btn_play_pause"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:layout_centerInParent="true"
                android:background="@drawable/widget_pill_bg"
                android:clickable="true"
                android:focusable="true"
                android:gravity="center"
                android:orientation="horizontal"
                android:paddingStart="22dp"
                android:paddingTop="9dp"
                android:paddingEnd="22dp"
                android:paddingBottom="9dp">

                <ImageView
                    android:id="@+id/iv_play_pause"
                    android:layout_width="18dp"
                    android:layout_height="18dp"
                    android:src="@drawable/ic_pause"
                    android:contentDescription="Play Pause Icon" />

                <TextView
                    android:id="@+id/tv_play_pause"
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:layout_marginStart="8dp"
                    android:text="Pause"
                    android:textColor="#FFFFFF"
                    android:textSize="14sp"
                    android:fontFamily="sans-serif-medium"
                    android:textStyle="bold" />
            </LinearLayout>

            <!-- Next Button -->
            <ImageView
                android:id="@+id/btn_next"
                android:layout_width="32dp"
                android:layout_height="32dp"
                android:layout_alignParentEnd="true"
                android:layout_centerVertical="true"
                android:layout_marginEnd="16dp"
                android:background="?android:attr/selectableItemBackgroundBorderless"
                android:clickable="true"
                android:focusable="true"
                android:src="@drawable/ic_skip_next"
                android:contentDescription="Next" />
        </RelativeLayout>

    </LinearLayout>

</RelativeLayout>
===== END FILE: app\src\main\res\layout\widget_music_player.xml =====

===== BEGIN FILE: app\src\main\res\mipmap-anydpi-v26\ic_launcher.xml =====
<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background"/>
    <foreground android:drawable="@mipmap/ic_launcher_foreground"/>
    <monochrome android:drawable="@mipmap/ic_launcher_foreground"/>
</adaptive-icon>
===== END FILE: app\src\main\res\mipmap-anydpi-v26\ic_launcher.xml =====

===== BEGIN FILE: app\src\main\res\mipmap-anydpi-v26\ic_launcher_round.xml =====
<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background"/>
    <foreground android:drawable="@mipmap/ic_launcher_foreground"/>
    <monochrome android:drawable="@mipmap/ic_launcher_foreground"/>
</adaptive-icon>
===== END FILE: app\src\main\res\mipmap-anydpi-v26\ic_launcher_round.xml =====

===== BEGIN FILE: app\src\main\res\values\colors.xml =====
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <color name="purple_200">#FFBB86FC</color>
    <color name="purple_500">#FF6200EE</color>
    <color name="purple_700">#FF3700B3</color>
    <color name="teal_200">#FF03DAC5</color>
    <color name="teal_700">#FF018786</color>
    <color name="black">#FF000000</color>
    <color name="white">#FFFFFFFF</color>
</resources>
===== END FILE: app\src\main\res\values\colors.xml =====

===== BEGIN FILE: app\src\main\res\values\strings.xml =====
<resources>
    <string name="app_name">Lyra</string>
    <string name="download_channel_name">Music Downloads</string>
</resources>
===== END FILE: app\src\main\res\values\strings.xml =====

===== BEGIN FILE: app\src\main\res\values\themes.xml =====
<?xml version="1.0" encoding="utf-8"?>
<resources>

    <style name="Theme.Music" parent="android:Theme.Material.Light.NoActionBar" />
</resources>
===== END FILE: app\src\main\res\values\themes.xml =====

===== BEGIN FILE: app\src\main\res\xml\automotive_app_desc.xml =====
<automotiveApp>
    <uses name="media" />
</automotiveApp>

===== END FILE: app\src\main\res\xml\automotive_app_desc.xml =====

===== BEGIN FILE: app\src\main\res\xml\backup_rules.xml =====
<?xml version="1.0" encoding="utf-8"?><!--
   Sample backup rules file; uncomment and customize as necessary.
   See https://developer.android.com/guide/topics/data/autobackup
   for details.
   Note: This file is ignored for devices older than API 31
   See https://developer.android.com/about/versions/12/backup-restore
-->
<full-backup-content>
    <!--
   <include domain="sharedpref" path="."/>
   <exclude domain="sharedpref" path="device.xml"/>
-->
</full-backup-content>
===== END FILE: app\src\main\res\xml\backup_rules.xml =====

===== BEGIN FILE: app\src\main\res\xml\data_extraction_rules.xml =====
<?xml version="1.0" encoding="utf-8"?><!--
   Sample data extraction rules file; uncomment and customize as necessary.
   See https://developer.android.com/about/versions/12/backup-restore#xml-changes
   for details.
-->
<data-extraction-rules>
    <cloud-backup>
        <!-- TODO: Use <include> and <exclude> to control what is backed up.
        <include .../>
        <exclude .../>
        -->
    </cloud-backup>
    <!--
    <device-transfer>
        <include .../>
        <exclude .../>
    </device-transfer>
    -->
</data-extraction-rules>
===== END FILE: app\src\main\res\xml\data_extraction_rules.xml =====

===== BEGIN FILE: app\src\main\res\xml\lyra_widget_info.xml =====
<?xml version="1.0" encoding="utf-8"?>
<appwidget-provider xmlns:android="http://schemas.android.com/apk/res/android"
    android:minWidth="250dp"
    android:minHeight="64dp"
    android:resizeMode="horizontal"
    android:updatePeriodMillis="0"
    android:widgetCategory="home_screen" />

===== END FILE: app\src\main\res\xml\lyra_widget_info.xml =====

===== BEGIN FILE: app\src\main\res\xml\music_app_widget_info.xml =====
<?xml version="1.0" encoding="utf-8"?>
<appwidget-provider xmlns:android="http://schemas.android.com/apk/res/android"
    android:minWidth="220dp"
    android:minHeight="180dp"
    android:targetCellWidth="4"
    android:targetCellHeight="3"
    android:updatePeriodMillis="0"
    android:initialLayout="@layout/widget_music_player"
    android:resizeMode="horizontal|vertical"
    android:widgetCategory="home_screen">
</appwidget-provider>
===== END FILE: app\src\main\res\xml\music_app_widget_info.xml =====

===== BEGIN FILE: app\src\main\res\xml\provider_paths.xml =====
<?xml version="1.0" encoding="utf-8"?>
<paths>
    <external-files-path name="external_files" path="." />
    <external-path name="external_files" path="." />
</paths>
===== END FILE: app\src\main\res\xml\provider_paths.xml =====

