package com.deep.musicplayer.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.deep.musicplayer.ui.player.styles.*

@Composable
fun NowPlaying(
    state: PlayerUiState,
    actions: PlayerActions,
    style: PlayerStyle,
    modifier: Modifier = Modifier
) {
    when (style) {
        PlayerStyle.V8 -> PlayerV8(state = state, actions = actions, modifier = modifier)
        PlayerStyle.V9 -> PlayerV9(state = state, actions = actions, modifier = modifier)
        PlayerStyle.V10 -> PlayerV10(state = state, actions = actions, modifier = modifier)
    }
}
