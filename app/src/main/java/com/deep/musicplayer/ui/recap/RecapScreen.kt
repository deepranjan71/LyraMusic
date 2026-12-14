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
