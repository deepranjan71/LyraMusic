package com.deep.musicplayer.ui.applemusic

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

enum class NowPlayingLayout { Card, Hero }

@Composable
fun NowPlaying(
    style: NowPlayingLayout,
    ui: NowPlayingUi,
    seed: Color,
    actions: NowPlayingActions,
    modifier: Modifier = Modifier,
    heroImage: Any? = null,
) {
    FullScreenCanvasPlayer(ui, seed, actions, modifier = modifier)
}

@Composable
fun NowPlayingHero(
    ui: NowPlayingUi,
    seed: Color,
    actions: NowPlayingActions,
    modifier: Modifier = Modifier,
    heroImage: Any? = null,
) {
    FullScreenCanvasPlayer(ui, seed, actions, modifier = modifier)
}
