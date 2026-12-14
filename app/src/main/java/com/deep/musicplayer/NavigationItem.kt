package com.deep.musicplayer

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.rounded.Home
import androidx.compose.ui.graphics.vector.ImageVector

sealed class Screen(val route: String, val title: String, val icon: ImageVector) {
    object ListenNow : Screen("listen_now", "Home", Icons.Rounded.Home)
    object Explore : Screen("explore", "Explore", Icons.Default.Explore)
    object Search : Screen("search", "Search", Icons.Default.Search)
    object Recap : Screen("recap", "Recap", Icons.Default.FavoriteBorder)
    object Library : Screen("library", "Library", Icons.Default.LibraryMusic)
    object Together : Screen("together", "Together", Icons.Default.Group)
}
