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
import androidx.annotation.Keep
import coil.compose.AsyncImage
import com.deep.musicplayer.Track
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

@Keep
data class VideoItem(
    val id: String,
    val title: String,
    val channel: String,
    val durationSec: Long,
    val thumbnail: String?,
    val track: Track,
)

@Keep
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
    var query by remember { mutableStateOf(initialQuery) }
    var results by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var searchRequestId by remember { mutableIntStateOf(0) }
    var handledSearchRequestId by remember { mutableIntStateOf(0) }

    LaunchedEffect(initialQuery) {
        query = initialQuery
    }

    LaunchedEffect(query, searchRequestId) {
        val qToRun = query.trim()
        if (qToRun.length < 2) {
            results = emptyList()
            error = null
            loading = false
            return@LaunchedEffect
        }

        if (searchRequestId == handledSearchRequestId) delay(300)
        handledSearchRequestId = searchRequestId
        loading = true
        error = null
        try {
            val searchResults = VideoSearch.search(qToRun)
            currentCoroutineContext().ensureActive()
            results = searchResults
            if (results.isEmpty()) error = "No videos found for \"$qToRun\""
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = "Video search failed: ${e.message}"
        } finally {
            if (currentCoroutineContext().isActive) loading = false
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
                    keyboardActions = KeyboardActions(onSearch = { searchRequestId++ }),
                    shape = RoundedCornerShape(24.dp),
                )
                IconButton(onClick = { searchRequestId++ }) { Icon(Icons.Rounded.Search, "Search") }
            }
        }

        Box(Modifier.fillMaxSize()) {
            when {
                error != null -> Text(
                    error.orEmpty(),
                    Modifier.align(Alignment.Center).padding(24.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                results.isEmpty() && loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                else -> LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(results, key = { it.id }) { video ->
                        VideoRow(video) {
                            onTrackSelected(listOf(video.track), 0)
                        }
                    }
                }
            }
            if (loading && results.isNotEmpty()) {
                CircularProgressIndicator(
                    Modifier.align(Alignment.TopCenter).padding(top = 12.dp).size(24.dp),
                    strokeWidth = 2.dp,
                )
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
