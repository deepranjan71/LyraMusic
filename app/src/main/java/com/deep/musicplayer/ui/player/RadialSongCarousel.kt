package com.deep.musicplayer.ui.player

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deep.musicplayer.Track
import kotlin.math.abs

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RadialSongCarousel(
    tracks: List<Track>,
    currentIndex: Int,
    onSongSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    val listState = rememberLazyListState()
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val density = LocalDensity.current

    val itemWidthDp = 170.dp
    val itemWidthPx = with(density) { itemWidthDp.toPx() }
    val spacingDp = 12.dp

    var parentWidthPx by remember { mutableFloatStateOf(0f) }
    var hasInitialScrolled by remember { mutableStateOf(false) }
    var lastScrolledIndex by remember { mutableIntStateOf(-1) }

    LaunchedEffect(currentIndex, parentWidthPx) {
        if (parentWidthPx <= 0f) return@LaunchedEffect
        if (!hasInitialScrolled || lastScrolledIndex != currentIndex) {
            val offset = (parentWidthPx / 2f - itemWidthPx / 2f).toInt()
            listState.scrollToItem(currentIndex.coerceIn(0, (tracks.size - 1).coerceAtLeast(0)), -offset)
            hasInitialScrolled = true
            lastScrolledIndex = currentIndex
        }
    }

    val centeredIndex by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val items = info.visibleItemsInfo
            if (items.isEmpty()) return@derivedStateOf currentIndex
            val center = info.viewportStartOffset + (info.viewportEndOffset - info.viewportStartOffset) / 2f
            var closest = currentIndex
            var minDist = Float.MAX_VALUE
            for (item in items) {
                val d = abs(item.offset + item.size / 2f - center)
                if (d < minDist) { minDist = d; closest = item.index }
            }
            closest
        }
    }

    var userScrolling by remember { mutableStateOf(false) }
    val isDragging by listState.interactionSource.collectIsDraggedAsState()

    LaunchedEffect(isDragging) {
        if (isDragging) userScrolling = true
    }

    LaunchedEffect(listState.isScrollInProgress) {
        if (!listState.isScrollInProgress && userScrolling) {
            userScrolling = false
            val snapped = centeredIndex
            if (snapped != currentIndex && snapped in tracks.indices) {
                lastScrolledIndex = snapped
                onSongSelected(snapped)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .onGloballyPositioned { parentWidthPx = it.size.width.toFloat() },
        contentAlignment = Alignment.Center
    ) {
        if (parentWidthPx > 0f) {
            val padH = with(density) { (parentWidthPx / 2f - itemWidthPx / 2f).toDp() }

            LazyRow(
                state = listState,
                flingBehavior = flingBehavior,
                contentPadding = PaddingValues(horizontal = padH),
                horizontalArrangement = Arrangement.spacedBy(spacingDp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(
                    items = tracks,
                    key = { _, trk -> trk.id }
                ) { index, trk ->
                    val isSelected = index == centeredIndex

                    Column(
                        horizontalAlignment = Alignment.Start,
                        modifier = Modifier
                            .width(itemWidthDp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isSelected) accentColor.copy(alpha = 0.25f) else Color.Transparent
                            )
                            .clickable { onSongSelected(index) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = String.format("%02d", index + 1),
                                color = if (isSelected) accentColor else Color.White.copy(alpha = 0.4f),
                                fontSize = if (isSelected) 10.sp else 9.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = trk.title,
                                color = if (isSelected) Color.White else Color.White.copy(alpha = 0.6f),
                                fontSize = if (isSelected) 13.sp else 11.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.height(1.dp))
                        Text(
                            text = trk.artist.uppercase(),
                            color = if (isSelected) accentColor.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.35f),
                            fontSize = if (isSelected) 9.sp else 8.sp,
                            fontWeight = FontWeight.Normal,
                            letterSpacing = 0.8.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 22.dp)
                        )
                    }
                }
            }
        }
    }
}
