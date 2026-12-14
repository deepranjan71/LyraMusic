package com.deep.musicplayer.ui.applemusic

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

sealed interface LyricMixState {
    object Idle : LyricMixState
    data class Building(val done: Int, val total: Int) : LyricMixState
    data class Ready(val links: Int, val songs: Int) : LyricMixState
    object NoLinks : LyricMixState
}

/** Pill shown under the Play / Shuffle row for Best Part Automix. */
@Composable
fun BestPartMixRow(
    isActive: Boolean,
    songCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = if (isActive) "⚡ Best Part Automix ON" else "⚡ Best Part Automix"
    val subtitle = if (isActive) {
        "Playing $songCount peak highlights with 5s DJ crossfades · tap to turn off"
    } else {
        "Start 5s before best part & DJ crossfade through peak highlights"
    }

    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (isActive) Color(0xFF00E676).copy(alpha = 0.28f) else Color.White.copy(alpha = 0.14f))
            .bouncyClick(onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = if (isActive) Color(0xFF00E676) else Color.White,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = Color.White.copy(alpha = 0.70f), fontSize = 12.sp)
        }
    }
}

@Composable
fun LyricMixRow(
    state: LyricMixState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val active = state is LyricMixState.Ready
    BestPartMixRow(
        isActive = active,
        songCount = (state as? LyricMixState.Ready)?.songs ?: 0,
        onClick = onClick,
        modifier = modifier
    )
}
