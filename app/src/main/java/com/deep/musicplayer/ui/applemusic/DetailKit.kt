package com.deep.musicplayer.ui.applemusic

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import com.deep.musicplayer.ui.components.longPressMenuClickable
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.deep.musicplayer.Album
import com.deep.musicplayer.Artist
import com.deep.musicplayer.Track
import dev.chrisbanes.haze.HazeState
import java.util.Locale

// ---------- Models ----------

data class AppleTrack(
    val id: String,
    val title: String,
    val artist: String,
    val art: Any? = null,
    val explicit: Boolean = false,
    val plays: Long? = null,
    val saved: Boolean = false,
)

fun AppleTrack.toTrack(): Track = Track(
    id = id,
    title = title,
    artist = artist,
    thumbnailUrl = art?.toString().orEmpty()
)

data class ArtistUi(
    val name: String,
    val monthlyListeners: String,
    val photo: Any?,
    val avatar: Any?,
    val seed: Color,
    val likedCount: Int,
    val following: Boolean,
    val popular: List<AppleTrack>,
    val latestRelease: AppleTrack? = null,
    val recentAlbum: Album? = null,
    val albums: List<Album> = emptyList(),
    val singles: List<Album> = emptyList(),
    val fromLibrary: List<Album> = emptyList(),
    val featuredOn: List<Album> = emptyList(),
    val artistPlaylists: List<Album> = emptyList(),
    val similarArtists: List<Artist> = emptyList(),
    val bio: String = ""
)

data class AlbumUi(
    val title: String,
    val artist: String,
    val artistAvatar: Any?,
    val meta: String,
    val art: Any?,
    val seed: Color,
    val tracks: List<AppleTrack>,
    val footer: String,
)

// ---------- Hero ----------

/** Image that bleeds under the status bar and dissolves into the page background. */
@Composable
fun HeroImage(
    model: Any?,
    aspectRatio: Float,
    modifier: Modifier = Modifier,
    parallax: () -> Float = { 0f },
) {
    key(model?.toString()) {
        AsyncImage(
            model = model,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .fillMaxWidth()
                .aspectRatio(aspectRatio)
                .graphicsLayer {
                    translationY = parallax() * 0.5f
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.00f to Color.Black,
                        0.55f to Color.Black,
                        1.00f to Color.Transparent,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            },
        )
    }
}

// ---------- Top bar (floating glass back / more) ----------

@Composable
fun GlassCircleButton(
    icon: ImageVector,
    description: String,
    haze: HazeState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .size(44.dp)
            .glass(haze, CircleShape)
            .bouncyClick(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

/** Place this OUTSIDE the hazeSource box so the glass can blur the hero behind it. */
@Composable
fun DetailTopBar(
    haze: HazeState,
    onBack: () -> Unit,
    onShare: () -> Unit = {},
    onProfile: () -> Unit = {},
    onMore: () -> Unit = {}
) {
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        GlassCircleButton(Icons.Rounded.ArrowBackIosNew, "Back", haze, onBack)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassCircleButton(Icons.Rounded.Share, "Share", haze, onShare)
            GlassCircleButton(Icons.Rounded.MoreHoriz, "More", haze, onMore)
        }
    }
}

// ---------- Action row: shuffle | wide white play button | secondary ----------

@Composable
fun ActionRow(
    isPlaying: Boolean,
    seed: Color,
    secondaryIcon: ImageVector,
    secondaryDescription: String,
    onPlayPause: () -> Unit,
    onShuffle: () -> Unit,
    onSecondary: () -> Unit,
    onLyricMix: (() -> Unit)? = null,
    isLyricMixBuilding: Boolean = false,
    onBestPartAutomix: (() -> Unit)? = null,
    isBestPartAutomixActive: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 1. Lyric Mix Button (if enabled)
        if (onLyricMix != null) {
            Box(
                Modifier
                    .size(48.dp)
                    .appGlass(
                        shape = CircleShape,
                        tier = GlassTier.ACCENT,
                        accent = Color(0xFF1ED760),
                        sampleBackdrop = false
                    )
                    .bouncyClick(onClick = { if (!isLyricMixBuilding) onLyricMix() }),
                contentAlignment = Alignment.Center,
            ) {
                if (isLyricMixBuilding) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = Color(0xFF1ED760),
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        contentDescription = "Lyric Mix",
                        tint = Color(0xFF1ED760),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        if (onBestPartAutomix != null) {
            Row(
                Modifier
                    .height(48.dp)
                    .clip(CircleShape)
                    .background(
                        if (isBestPartAutomixActive) Color(0xFF00E676).copy(alpha = 0.24f)
                        else Color.White.copy(alpha = 0.12f)
                    )
                    .bouncyClick(onBestPartAutomix)
                    .padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = if (isBestPartAutomixActive) Color(0xFF00E676) else Color.White,
                    modifier = Modifier.size(17.dp),
                )
                Text(
                    text = if (isBestPartAutomixActive) "Mix On" else "Best Part",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }

        // Shuffle Button (Translucent Circle)
        Box(
            Modifier
                .size(48.dp)
                .appGlass(shape = CircleShape, tier = GlassTier.CHROME, sampleBackdrop = false)
                .bouncyClick(onShuffle),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Shuffle,
                contentDescription = "Shuffle",
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
        }

        // Wide white Play button
        Row(
            Modifier
                .weight(1f)
                .height(48.dp)
                .clip(CircleShape)
                .background(Color.White)
                .bouncyClick(onPlayPause),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = Color.Black,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (isPlaying) "Pause" else "Play",
                color = Color.Black,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        // Secondary Action Button (Translucent Circle)
        Box(
            Modifier
                .size(48.dp)
                .appGlass(shape = CircleShape, tier = GlassTier.CHROME, sampleBackdrop = false)
                .bouncyClick(onSecondary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                secondaryIcon,
                contentDescription = secondaryDescription,
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun TonalCircle(icon: ImageVector, description: String, bg: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(bg).bouncyClick(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

// ---------- Latest Release / Recent Album Frosted Border Card Tile ----------

@Composable
fun RecentAlbumTile(
    album: Album?,
    latestTrack: AppleTrack? = null,
    artistName: String = "",
    onClick: () -> Unit = {},
    onAdd: () -> Unit = {}
) {
    if (album == null && latestTrack == null) return
    val title = album?.title ?: latestTrack?.title ?: return
    val art = album?.coverUrl ?: latestTrack?.art

    val yearRegex = Regex("\\b(19\\d{2}|20\\d{2})\\b")
    val yearStr = yearRegex.find(album?.year.orEmpty())?.value
        ?: yearRegex.find(album?.title.orEmpty())?.value
        ?: album?.year?.takeIf { it.isNotBlank() && it != "Album" && !it.contains("song", ignoreCase = true) }
        ?: ""

    val topMeta = if (album != null) {
        if (yearStr.isNotBlank()) "Album • $yearStr" else "Album"
    } else {
        "Single"
    }
    val bottomMeta = if (album != null) "Recent Album" else "Latest Release"

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .appGlass(shape = RoundedCornerShape(22.dp), tier = GlassTier.SUBTLE, sampleBackdrop = false)
            .bouncyClick(onClick)
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = art,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(68.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.1f))
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = topMeta,
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = bottomMeta,
                    color = Color.White.copy(alpha = 0.70f),
                    fontSize = 12.sp
                )
            }
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .appGlass(shape = CircleShape, tier = GlassTier.CHROME, sampleBackdrop = false)
                    .bouncyClick(onAdd),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Add to Library",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
fun LatestReleaseTile(
    latest: AppleTrack?,
    artistName: String,
    onClick: () -> Unit = {}
) {
    RecentAlbumTile(
        album = null,
        latestTrack = latest,
        artistName = artistName,
        onClick = onClick,
        onAdd = onClick
    )
}

// ---------- Rows ----------

@Composable
fun ExplicitBadge() {
    Box(
        Modifier.size(14.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(0.55f)),
        contentAlignment = Alignment.Center,
    ) {
        Text("E", color = Color.Black, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun EqualizerBars(playing: Boolean, color: Color, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "eq")
    val bars = listOf(0, 200, 400).map { delay ->
        transition.animateFloat(
            initialValue = 0.3f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                tween(durationMillis = 600, delayMillis = delay, easing = LinearEasing),
                RepeatMode.Reverse,
            ),
            label = "bar$delay",
        )
    }
    Row(
        modifier.height(12.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        bars.forEach { bar ->
            Box(
                Modifier
                    .width(2.5.dp)
                    .fillMaxHeight(if (playing) bar.value else 0.35f)
                    .background(color, RoundedCornerShape(1.dp)),
            )
        }
    }
}

private fun Long.spaced(): String =
    String.format(Locale.US, "%,d", this).replace(',', ' ')

/** Song row that ALWAYS displays the singer/artist name under the track title. */
@Composable
fun ArtistSongRow(
    index: Int,
    title: String,
    artist: String,
    art: Any?,
    isCurrent: Boolean,
    isPlaying: Boolean,
    accent: Color,
    onClick: () -> Unit,
    onMore: () -> Unit,
    explicit: Boolean = false,
    extra: String? = null,
    showDivider: Boolean = true,
) {
    val subtitle = listOfNotNull(artist.takeIf { it.isNotBlank() }, extra).joinToString(" \u2022 ")

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier
                    .weight(1f)
                    .longPressMenuClickable(
                        title = title,
                        subtitle = subtitle,
                        artworkUrl = art?.toString(),
                        onClick = onClick,
                        onLongClick = onMore
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(32.dp), contentAlignment = Alignment.CenterStart) {
                    if (isCurrent) EqualizerBars(isPlaying, accent)
                    else Text("$index", color = Color.White.copy(0.70f), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
                if (art != null) {
                    AsyncImage(
                        model = art,
                        contentDescription = null,
                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(0.08f)),
                        contentScale = ContentScale.Crop,
                    )
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        title, color = if (isCurrent) accent else Color.White, fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (explicit) { ExplicitBadge(); Spacer(Modifier.width(4.dp)) }
                        Text(
                            subtitle, color = Color.White.copy(0.55f), fontSize = 13.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Box(Modifier.size(36.dp).bouncyClick(onMore), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.MoreVert, "More", tint = Color.White.copy(0.60f), modifier = Modifier.size(20.dp))
            }
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 48.dp, end = 16.dp),
                thickness = 0.5.dp,
                color = Color.White.copy(alpha = 0.14f)
            )
        }
    }
}

/** "Popular" row on the artist screen: index | thumbnail | title + artist name | 3-dot options menu. */
@Composable
fun ArtistTrackRow(
    index: Int,
    track: AppleTrack,
    isCurrent: Boolean,
    isPlaying: Boolean,
    accent: Color,
    onClick: () -> Unit,
    onMore: () -> Unit,
    showDivider: Boolean = true,
) {
    ArtistSongRow(
        index = index,
        title = track.title,
        artist = track.artist,
        art = track.art,
        isCurrent = isCurrent,
        isPlaying = isPlaying,
        accent = accent,
        onClick = onClick,
        onMore = onMore,
        explicit = track.explicit,
        extra = track.plays?.spaced(),
        showDivider = showDivider
    )
}

/** Album / Playlist track row: index | thumbnail | title + artist | saved check | 3-dot options menu. */
@Composable
fun AlbumTrackRow(
    index: Int,
    track: AppleTrack,
    isCurrent: Boolean,
    isPlaying: Boolean,
    accent: Color,
    onClick: () -> Unit,
    onMore: () -> Unit,
    showThumbnail: Boolean = true,
    fallbackArt: Any? = null,
    showDivider: Boolean = true,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .bouncyClick(onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(32.dp), contentAlignment = Alignment.CenterStart) {
                if (isCurrent) EqualizerBars(isPlaying, accent)
                else Text("$index", color = Color.White.copy(0.70f), fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
            val artUrl = track.art?.toString()?.takeIf { it.isNotBlank() } ?: fallbackArt
            if (showThumbnail && artUrl != null) {
                AsyncImage(
                    model = artUrl,
                    contentDescription = null,
                    modifier = Modifier.size(46.dp).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(0.08f)),
                    contentScale = ContentScale.Crop,
                )
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    track.title, color = if (isCurrent) accent else Color.White,
                    fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (track.artist.isNotBlank() && track.artist != "Unknown Artist") {
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (track.explicit) { ExplicitBadge(); Spacer(Modifier.width(4.dp)) }
                        Text(
                            track.artist,
                            color = Color.White.copy(0.55f),
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            if (track.saved) {
                Icon(Icons.Rounded.CheckCircle, "In library", tint = accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
            }
            Box(
                Modifier.size(36.dp).bouncyClick(onMore),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.MoreVert, "More", tint = Color.White.copy(0.60f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 48.dp, end = 16.dp),
                thickness = 0.5.dp,
                color = Color.White.copy(alpha = 0.14f)
            )
        }
    }
}

@Composable
fun CenteredTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        title, modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp),
        color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.titleLarge.copy(fontSize = 36.sp, fontWeight = FontWeight.Bold),
    )
}
