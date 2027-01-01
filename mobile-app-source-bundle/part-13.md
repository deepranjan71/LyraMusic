# Lyra Music Android App - Complete Source Bundle

Generated from current mobile app sources. Each part ends only at a complete file boundary; use all parts in numerical order for the full bundle. API-key-shaped strings are redacted. Binary assets, generated dumps, TV module, and local signing configuration are excluded.

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\onboarding\OnboardingScreen.kt =====
@file:Suppress("DEPRECATION")

package com.deep.musicplayer.ui.onboarding

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import coil.compose.AsyncImage
import com.deep.musicplayer.R
import com.deep.musicplayer.SettingsManager
import com.deep.musicplayer.data.spotify.SpotifyAuthManager
import com.deep.musicplayer.ui.auth.SpotifyLoginDialog
import com.deep.musicplayer.ui.auth.YtMusicLoginDialog
import kotlinx.coroutines.launch
import kotlin.math.abs

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OnboardingScreen(
    onComplete: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { 9 })
    val prefs = remember { context.getSharedPreferences("AppSettings", Context.MODE_PRIVATE) }
    val vibrator = remember { context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator }
    val hasHaptics = remember { vibrator?.hasVibrator() == true }

    var isLoggedIn by remember { mutableStateOf(SpotifyAuthManager.isLoggedIn) }
    var userName by remember { mutableStateOf(SpotifyAuthManager.userName ?: "Connected User") }
    var userProfileUrl by remember { mutableStateOf(SpotifyAuthManager.userAvatar) }

    LaunchedEffect(SpotifyAuthManager.isLoggedIn, SpotifyAuthManager.userName, SpotifyAuthManager.userAvatar) {
        isLoggedIn = SpotifyAuthManager.isLoggedIn
        userName = SpotifyAuthManager.userName ?: "Connected User"
        userProfileUrl = SpotifyAuthManager.userAvatar
    }

    var hapticsLevel by rememberSaveable { mutableFloatStateOf(prefs.getFloat("vibration_strength", 80f)) }
    var themeMode by rememberSaveable { mutableStateOf(prefs.getString("theme_mode", "system") ?: "system") }
    var hideNavLabels by rememberSaveable { mutableStateOf(prefs.getBoolean("hide_nav_labels", false)) }
    var dynamicNavStyle by rememberSaveable { mutableStateOf(prefs.getBoolean("dynamic_nav_style", false)) }

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    val notifPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.POST_NOTIFICATIONS
    } else null
    val micPermission = Manifest.permission.RECORD_AUDIO

    var audioGranted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED) }
    var notifGranted by remember { mutableStateOf(notifPermission?.let { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED } ?: true) }
    var micGranted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, micPermission) == PackageManager.PERMISSION_GRANTED) }

    val audioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        audioGranted = granted || ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifGranted = granted || (notifPermission?.let { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED } ?: true)
    }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        micGranted = granted || ContextCompat.checkSelfPermission(context, micPermission) == PackageManager.PERMISSION_GRANTED
    }

    Scaffold(
        bottomBar = {
            val isNextEnabled = if (pagerState.currentPage == 4) audioGranted else true
            SetupBottomBar(
                pagerState = pagerState,
                isNextEnabled = isNextEnabled,
                onNextClicked = {
                    if (isNextEnabled && pagerState.currentPage < pagerState.pageCount - 1) {
                        scope.launch {
                            pagerState.animateScrollToPage(
                                page = pagerState.currentPage + 1,
                                animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow)
                            )
                        }
                    }
                },
                onBackClicked = {
                    if (pagerState.currentPage > 0) {
                        scope.launch {
                            pagerState.animateScrollToPage(
                                page = pagerState.currentPage - 1,
                                animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow)
                            )
                        }
                    }
                },
                onFinishClicked = {
                    prefs.edit {
                        putBoolean("has_seen_onboarding_lyra", true)
                            .putFloat("vibration_strength", hapticsLevel)
                            .putString("theme_mode", themeMode)
                            .putBoolean("hide_nav_labels", hideNavLabels)
                            .putBoolean("dynamic_nav_style", dynamicNavStyle)
                    }
                    onComplete()
                }
            )
        }
    ) { paddingValues ->
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = false,
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) { page ->
            val pageOffsetProvider = {
                (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
            }

            Box(modifier = Modifier.fillMaxSize()) {
                when (page) {
                    0 -> WelcomePage(pageOffsetProvider)
                    1 -> EcosystemPage(pageOffsetProvider)
                    2 -> FeatureListPage(pageOffsetProvider)
                    3 -> SignInPage(
                        pageOffsetProvider = pageOffsetProvider,
                        isLoggedIn = isLoggedIn,
                        userName = userName,
                        userProfileUrl = userProfileUrl,
                        onLoginSuccess = { isLoggedIn = true },
                        onGuestClick = {
                            scope.launch {
                                pagerState.animateScrollToPage(4)
                            }
                        }
                    )
                    4 -> PermissionsPage(
                        pageOffsetProvider = pageOffsetProvider,
                        audioGranted = audioGranted,
                        notifGranted = notifGranted,
                        micGranted = micGranted,
                        onRequestAudio = { audioLauncher.launch(audioPermission) },
                        onRequestNotif = {
                            if (notifPermission != null) {
                                notifLauncher.launch(notifPermission)
                            } else {
                                notifGranted = true
                            }
                        },
                        onRequestMic = { micLauncher.launch(micPermission) }
                    )
                    5 -> ThemeSelectionPage(
                        pageOffsetProvider = pageOffsetProvider,
                        themeMode = themeMode,
                        onThemeChanged = {
                            themeMode = it
                            prefs.edit { putString("theme_mode", it) }
                            SettingsManager.togglePureAmoledMode(it == "dark")
                        }
                    )
                    6 -> NavigationStylePage(
                        pageOffsetProvider = pageOffsetProvider,
                        hideNavLabels = hideNavLabels,
                        dynamicNavStyle = dynamicNavStyle,
                        onHideNavLabelsChanged = {
                            hideNavLabels = it
                            prefs.edit { putBoolean("hide_nav_labels", it) }
                        },
                        onDynamicNavStyleChanged = {
                            dynamicNavStyle = it
                            prefs.edit { putBoolean("dynamic_nav_style", it) }
                        }
                    )
                    7 -> PreferencesPage(
                        pageOffsetProvider = pageOffsetProvider,
                        hapticsLevel = hapticsLevel,
                        onHapticsLevelChanged = {
                            hapticsLevel = it
                            prefs.edit { putFloat("vibration_strength", it) }
                            if (it > 0 && hasHaptics && vibrator != null) {
                                try {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        val amplitude = (it / 100f * 255).toInt().coerceIn(1, 255)
                                        vibrator.vibrate(VibrationEffect.createOneShot(50, amplitude))
                                    } else {
                                        @Suppress("DEPRECATION")
                                        vibrator.vibrate(50)
                                    }
                                } catch (_: Exception) {}
                            }
                        }
                    )
                    8 -> FinishPage(
                        pageOffsetProvider = pageOffsetProvider,
                        isLoggedIn = isLoggedIn,
                        userProfileUrl = userProfileUrl
                    )
                }
            }
        }
    }
}

@SuppressLint("ConfigurationScreenWidthHeight")
@Composable
fun ImmersivePageLayout(
    pageOffsetProvider: () -> Float,
    drawableRes: Int?,
    imageUrl: String? = null,
    imageScale: Float = 1f,
    iconTint: Color = MaterialTheme.colorScheme.onSurface,
    content: @Composable () -> Unit
) {
    val configuration = LocalConfiguration.current
    val screenWidth = configuration.screenWidthDp.dp
    val horizontalPadding = if (screenWidth < 360.dp) 20.dp else if (screenWidth > 480.dp) 32.dp else 28.dp
    val verticalPadding = if (screenWidth < 360.dp) 16.dp else if (screenWidth > 480.dp) 24.dp else 20.dp

    Column(modifier = Modifier.fillMaxSize()) {
        // Image Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 24.dp, vertical = 32.dp)
                .graphicsLayer {
                    val offset = pageOffsetProvider()
                    translationX = offset * 15f
                    rotationZ = offset * 2f
                    scaleX = imageScale + abs(offset * 0.08f)
                    scaleY = imageScale + abs(offset * 0.08f)
                }
        ) {
            if (imageUrl != null) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = "Background decoration",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(CircleShape)
                )
            } else if (drawableRes != null) {
                Image(
                    painter = painterResource(id = drawableRes),
                    contentDescription = "Background decoration",
                    contentScale = ContentScale.Fit,
                    colorFilter = ColorFilter.tint(iconTint),
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(20.dp))
                )
            } else {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxSize()
                ) {}
            }
        }

        // Content Area at bottom
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding, vertical = verticalPadding),
            verticalArrangement = Arrangement.Bottom,
            horizontalAlignment = Alignment.Start
        ) {
            content()
        }
    }
}

@Composable
fun WelcomePage(pageOffsetProvider: () -> Float) {
    ImmersivePageLayout(
        pageOffsetProvider = pageOffsetProvider,
        drawableRes = R.drawable.ic_launcher_png,
        iconTint = MaterialTheme.colorScheme.onSurface
    ) {
        Text(
            text = "Welcome\nto Lyra.",
            style = MaterialTheme.typography.displayMedium,
            fontWeight = FontWeight.Black,
            fontSize = 42.sp,
            lineHeight = 48.sp,
            letterSpacing = (-0.5).sp,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.graphicsLayer {
                val offset = pageOffsetProvider()
                translationY = offset * 30f
                alpha = 1f - abs(offset * 1.5f)
            }
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Let's set up everything for you",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Normal,
            fontSize = 18.sp,
            lineHeight = 28.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.graphicsLayer {
                val offset = pageOffsetProvider()
                translationY = offset * 50f
                alpha = 1f - abs(offset * 1.5f)
            }
        )
        Spacer(modifier = Modifier.height(48.dp))
    }
}

@Composable
fun EcosystemPage(pageOffsetProvider: () -> Float) {
    ImmersivePageLayout(
        pageOffsetProvider = pageOffsetProvider,
        drawableRes = R.drawable.app_logo_mark,
        iconTint = MaterialTheme.colorScheme.onSurface
    ) {
        Text(
            text = "Your\nComplete\nEcosystem.",
            style = MaterialTheme.typography.displayMedium,
            fontWeight = FontWeight.Black,
            fontSize = 42.sp,
            lineHeight = 48.sp,
            letterSpacing = (-0.5).sp,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.graphicsLayer {
                val offset = pageOffsetProvider()
                translationY = offset * -30f
                alpha = 1f - abs(offset * 1.5f)
            }
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Stream millions of tracks or play your local library, perfectly synced.",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Normal,
            fontSize = 18.sp,
            lineHeight = 28.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.graphicsLayer {
                val offset = pageOffsetProvider()
                translationY = offset * -60f
                alpha = 1f - abs(offset * 1.5f)
            }
        )
        Spacer(modifier = Modifier.height(48.dp))
    }
}

@Composable
fun FeatureListPage(pageOffsetProvider: () -> Float) {
    ImmersivePageLayout(
        pageOffsetProvider = pageOffsetProvider,
        drawableRes = R.drawable.app_logo_mark,
        iconTint = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "Stream",
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 32.sp,
                lineHeight = 40.sp,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.graphicsLayer {
                    val offset = pageOffsetProvider()
                    translationY = offset * 20f
                    alpha = 1f - abs(offset * 1.5f)
                }
            )
            Text(
                text = "Discover",
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 32.sp,
                lineHeight = 40.sp,
                color = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.graphicsLayer {
                    val offset = pageOffsetProvider()
                    translationY = offset * 40f
                    alpha = 1f - abs(offset * 1.5f)
                }
            )
            Text(
                text = "Sing Along.",
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 32.sp,
                lineHeight = 40.sp,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.graphicsLayer {
                    val offset = pageOffsetProvider()
                    translationY = offset * 60f
                    alpha = 1f - abs(offset * 1.5f)
                }
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = "Karaoke lyrics, powerful search, and offline downloads all in one place.",
            style = MaterialTheme.typography.bodyLarge,
            fontSize = 16.sp,
            lineHeight = 24.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.graphicsLayer {
                val offset = pageOffsetProvider()
                translationY = offset * 80f
                alpha = 1f - abs(offset * 1.5f)
            }
        )
        Spacer(modifier = Modifier.height(48.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeSelectionPage(
    pageOffsetProvider: () -> Float,
    themeMode: String,
    onThemeChanged: (String) -> Unit
) {
    ImmersivePageLayout(
        pageOffsetProvider = pageOffsetProvider,
        drawableRes = R.drawable.app_logo_mark,
        iconTint = MaterialTheme.colorScheme.onSurface
    ) {
        Text(
            text = "Style it\nyour way.",
            style = MaterialTheme.typography.displayMedium,
            fontWeight = FontWeight.Black,
            fontSize = 42.sp,
            lineHeight = 48.sp,
            letterSpacing = (-0.5).sp,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.graphicsLayer {
                val offset = pageOffsetProvider()
                translationY = offset * -30f
                alpha = 1f - abs(offset * 1.5f)
            }
        )

        Spacer(modifier = Modifier.height(32.dp))

        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            listOf(
                Triple("system", "System Default", Icons.Default.Settings),
                Triple("dark", "Dark Mode", Icons.Default.DarkMode),
                Triple("light", "Light Mode", Icons.Default.LightMode)
            ).forEachIndexed { index, (mode, label, _) ->
                Card(
                    onClick = { onThemeChanged(mode) },
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (themeMode == mode) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 72.dp)
                        .graphicsLayer {
                            val offset = pageOffsetProvider()
                            translationY = offset * (50f + (index * 40f))
                            alpha = 1f - abs(offset * 1.5f)
                        }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(20.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(if (themeMode == mode) MaterialTheme.colorScheme.primary else Color.Transparent),
                            contentAlignment = Alignment.Center
                        ) {
                            if (themeMode == mode) {
                                Icon(Icons.Default.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
                            }
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (themeMode == mode) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
fun NavigationStylePage(
    pageOffsetProvider: () -> Float,
    hideNavLabels: Boolean,
    dynamicNavStyle: Boolean,
    onHideNavLabelsChanged: (Boolean) -> Unit,
    onDynamicNavStyleChanged: (Boolean) -> Unit
) {
    ImmersivePageLayout(
        pageOffsetProvider = pageOffsetProvider,
        drawableRes = R.drawable.app_logo_mark,
        iconTint = MaterialTheme.colorScheme.onSurface
    ) {
        Text(
            text = "Navigate\nSeamlessly.",
            style = MaterialTheme.typography.displayMedium,
            fontWeight = FontWeight.Black,
            fontSize = 42.sp,
            lineHeight = 48.sp,
            letterSpacing = (-0.5).sp,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.graphicsLayer {
                val offset = pageOffsetProvider()
                translationY = offset * -30f
                alpha = 1f - abs(offset * 1.5f)
            }
        )

        Spacer(modifier = Modifier.height(48.dp))

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp)
                .graphicsLayer {
                    val offset = pageOffsetProvider()
                    translationY = offset * 25f
                    alpha = 1f - abs(offset * 1.5f)
                },
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            NavigationBar(
                modifier = Modifier.fillMaxWidth().height(if (dynamicNavStyle) 64.dp else 80.dp),
                containerColor = Color.Transparent,
                tonalElevation = 0.dp,
                windowInsets = WindowInsets(0.dp)
            ) {
                listOf("Home" to Icons.Default.Home, "Search" to Icons.Default.Search, "Library" to Icons.Default.LibraryMusic).forEachIndexed { index, item ->
                    val labelComposable: (@Composable () -> Unit)? = if (hideNavLabels) null else {
                        @Composable { Text(item.first) }
                    }
                    NavigationBarItem(
                        selected = index == 0,
                        onClick = {},
                        icon = { Icon(item.second, contentDescription = null) },
                        label = labelComposable,
                        alwaysShowLabel = !hideNavLabels
                    )
                }
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .graphicsLayer {
                    val offset = pageOffsetProvider()
                    translationY = offset * 50f
                    alpha = 1f - abs(offset * 1.5f)
                },
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Row(
                modifier = Modifier
                    .padding(20.dp)
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Hide Nav Labels",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Remove text labels from the bottom navigation bar.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    )
                }
                Spacer(modifier = Modifier.width(16.dp))
                Switch(checked = hideNavLabels, onCheckedChange = onHideNavLabelsChanged)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .graphicsLayer {
                    val offset = pageOffsetProvider()
                    translationY = offset * 100f
                    alpha = 1f - abs(offset * 1.5f)
                },
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Row(
                modifier = Modifier
                    .padding(20.dp)
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Dynamic Navbar",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Compact height with bold, elevated icons.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    )
                }
                Spacer(modifier = Modifier.width(16.dp))
                Switch(checked = dynamicNavStyle, onCheckedChange = onDynamicNavStyleChanged)
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@SuppressLint("MissingPermission")
@Composable
fun PreferencesPage(
    pageOffsetProvider: () -> Float,
    hapticsLevel: Float,
    onHapticsLevelChanged: (Float) -> Unit
) {
    ImmersivePageLayout(
        pageOffsetProvider = pageOffsetProvider,
        drawableRes = R.drawable.app_logo_mark,
        iconTint = MaterialTheme.colorScheme.onSurface
    ) {
        Text(
            text = "Sensory\nExperience.",
            style = MaterialTheme.typography.displayMedium,
            fontWeight = FontWeight.Black,
            fontSize = 42.sp,
            lineHeight = 48.sp,
            letterSpacing = (-0.5).sp,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.graphicsLayer {
                val offset = pageOffsetProvider()
                translationY = offset * -30f
                alpha = 1f - abs(offset * 1.5f)
            }
        )

        Spacer(modifier = Modifier.height(48.dp))

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .graphicsLayer {
                    val offset = pageOffsetProvider()
                    translationY = offset * 50f
                    alpha = 1f - abs(offset * 1.5f)
                },
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .fillMaxWidth()
            ) {
                Text(
                    text = "Music Haptics",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Adjust the intensity of beat-synced vibrations.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Slider(
                    value = hapticsLevel,
                    onValueChange = onHapticsLevelChanged,
                    valueRange = 0f..100f,
                    steps = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
fun PermissionsPage(
    pageOffsetProvider: () -> Float,
    audioGranted: Boolean,
    notifGranted: Boolean,
    micGranted: Boolean,
    onRequestAudio: () -> Unit,
    onRequestNotif: () -> Unit,
    onRequestMic: () -> Unit
) {
    ImmersivePageLayout(
        pageOffsetProvider = pageOffsetProvider,
        drawableRes = R.drawable.app_logo_mark,
        iconTint = MaterialTheme.colorScheme.onSurface
    ) {
        Text(
            text = "Enable\nPermissions.",
            style = MaterialTheme.typography.displayMedium,
            fontWeight = FontWeight.Black,
            fontSize = 42.sp,
            lineHeight = 48.sp,
            letterSpacing = (-0.5).sp,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.graphicsLayer {
                val offset = pageOffsetProvider()
                translationY = offset * -30f
                alpha = 1f - abs(offset * 1.5f)
            }
        )

        Spacer(modifier = Modifier.height(32.dp))

        // Audio Permission Card
        PermissionCard(
            title = "Music Library",
            description = "Access local audio files for offline playback.",
            icon = Icons.Default.LibraryMusic,
            isGranted = audioGranted,
            pageOffsetProvider = pageOffsetProvider,
            offsetMultiplier = 200f,
            onRequest = onRequestAudio
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Notification Permission Card
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            PermissionCard(
                title = "Playback Notifications",
                description = "Control music from your lock screen.",
                icon = Icons.Default.Notifications,
                isGranted = notifGranted,
                pageOffsetProvider = pageOffsetProvider,
                offsetMultiplier = 300f,
                onRequest = onRequestNotif
            )
            Spacer(modifier = Modifier.height(12.dp))
        }

        // Microphone Permission Card
        PermissionCard(
            title = "Audio Engine",
            description = "Required for immersive effects and synced lyrics.",
            icon = Icons.Default.Mic,
            isGranted = micGranted,
            pageOffsetProvider = pageOffsetProvider,
            offsetMultiplier = 400f,
            onRequest = onRequestMic
        )
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
fun PermissionCard(
    title: String,
    description: String,
    icon: ImageVector,
    isGranted: Boolean,
    pageOffsetProvider: () -> Float,
    offsetMultiplier: Float,
    onRequest: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .padding(horizontal = 0.dp, vertical = 6.dp)
            .graphicsLayer {
                val offset = pageOffsetProvider()
                translationY = offset * offsetMultiplier * 0.2f
                alpha = 1f - abs(offset * 1.5f)
            },
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        onClick = { if (!isGranted) onRequest() }
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 16.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(
                        if (isGranted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isGranted) Icons.Default.Check else icon,
                    contentDescription = "Permission icon",
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer {
                            scaleX = if (isGranted) 1.1f else 1f
                            scaleY = if (isGranted) 1.1f else 1f
                            alpha = if (isGranted) 1f else 0.8f
                        },
                    tint = if (isGranted) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!isGranted) {
                Spacer(modifier = Modifier.width(12.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Grant $title permission",
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
fun SignInPage(
    pageOffsetProvider: () -> Float,
    isLoggedIn: Boolean,
    userName: String,
    userProfileUrl: String?,
    onLoginSuccess: () -> Unit,
    onGuestClick: () -> Unit
) {
    var showSpotifyLoginDialog by remember { mutableStateOf(false) }
    var showYtMusicLoginDialog by remember { mutableStateOf(false) }

    if (showSpotifyLoginDialog) {
        SpotifyLoginDialog(
            onDismiss = { showSpotifyLoginDialog = false },
            onSuccess = {
                showSpotifyLoginDialog = false
                onLoginSuccess()
            }
        )
    }

    if (showYtMusicLoginDialog) {
        YtMusicLoginDialog(
            onDismiss = { showYtMusicLoginDialog = false },
            onSuccess = {
                showYtMusicLoginDialog = false
                onLoginSuccess()
            }
        )
    }

    ImmersivePageLayout(
        pageOffsetProvider = pageOffsetProvider,
        drawableRes = if (isLoggedIn && userProfileUrl != null) null else R.drawable.app_logo_mark,
        imageUrl = if (isLoggedIn) userProfileUrl else null,
        iconTint = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.Start
        ) {
            if (isLoggedIn) {
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = "Welcome,\n$userName",
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.Black,
                    fontSize = 42.sp,
                    lineHeight = 48.sp,
                    letterSpacing = (-0.5).sp,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.graphicsLayer {
                        val offset = pageOffsetProvider()
                        translationY = offset * -30f
                        alpha = 1f - abs(offset * 1.5f)
                    }
                )
                Spacer(modifier = Modifier.height(20.dp))
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(percent = 50),
                    modifier = Modifier.graphicsLayer {
                        val offset = pageOffsetProvider()
                        translationY = offset * -20f
                        alpha = 1f - abs(offset * 1.5f)
                    }
                ) {
                    Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Connected", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(modifier = Modifier.height(120.dp))
            } else {
                Text(
                    text = "Sign In &\nSync.",
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.Black,
                    fontSize = 42.sp,
                    lineHeight = 48.sp,
                    letterSpacing = (-0.5).sp,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.graphicsLayer {
                        val offset = pageOffsetProvider()
                        translationY = offset * -30f
                        alpha = 1f - abs(offset * 1.5f)
                    }
                )

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = "Connect Spotify or YouTube Music to sync playlists, liked songs, and recommendations.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 24.sp,
                    modifier = Modifier.graphicsLayer {
                        val offset = pageOffsetProvider()
                        translationY = offset * -20f
                        alpha = 1f - abs(offset * 1.5f)
                    }
                )

                Spacer(modifier = Modifier.height(32.dp))

                Button(
                    onClick = { showSpotifyLoginDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .graphicsLayer {
                            val offset = pageOffsetProvider()
                            translationY = offset * -10f
                            alpha = 1f - abs(offset * 1.5f)
                        },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF1ED760),
                        contentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                        contentDescription = "Spotify",
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Connect Spotify Account",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = { showYtMusicLoginDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .graphicsLayer {
                            val offset = pageOffsetProvider()
                            translationY = offset * -5f
                            alpha = 1f - abs(offset * 1.5f)
                        },
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.LibraryMusic,
                        contentDescription = "YouTube Music",
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Continue with YouTube Music",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedButton(
                    onClick = onGuestClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .graphicsLayer {
                            val offset = pageOffsetProvider()
                            alpha = 1f - abs(offset * 1.5f)
                        },
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Text(
                        text = "Continue as Guest",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
fun FinishPage(
    pageOffsetProvider: () -> Float,
    isLoggedIn: Boolean,
    userProfileUrl: String?
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    ImmersivePageLayout(
        pageOffsetProvider = pageOffsetProvider,
        drawableRes = if (isLoggedIn && userProfileUrl != null) null else R.drawable.app_logo_mark,
        imageUrl = if (isLoggedIn) userProfileUrl else null,
        iconTint = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.Start
        ) {
            Surface(
                shape = RoundedCornerShape(percent = 50),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                modifier = Modifier.graphicsLayer {
                    val offset = pageOffsetProvider()
                    translationY = offset * -30f
                    alpha = 1f - abs(offset * 1.5f)
                }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = pulseAlpha))
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Setup Complete",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "Ready to\nFlow.",
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.Black,
                fontSize = 42.sp,
                lineHeight = 48.sp,
                letterSpacing = (-0.5).sp,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.graphicsLayer {
                    val offset = pageOffsetProvider()
                    translationY = offset * -20f
                    alpha = 1f - abs(offset * 1.5f)
                }
            )

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "Your library is fully initialized and the engine is primed. It's time to immerse yourself in the ultimate auditory experience.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 24.sp,
                modifier = Modifier.graphicsLayer {
                    val offset = pageOffsetProvider()
                    translationY = offset * -10f
                    alpha = 1f - abs(offset * 1.5f)
                }
            )

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SetupBottomBar(
    modifier: Modifier = Modifier,
    pagerState: PagerState,
    isNextEnabled: Boolean = true,
    onNextClicked: () -> Unit,
    onBackClicked: () -> Unit,
    onFinishClicked: () -> Unit
) {
    val morphAnimationSpec = tween<Float>(durationMillis = 600, easing = FastOutSlowInEasing)
    val rotationAnimationSpec = tween<Float>(durationMillis = 900, easing = FastOutSlowInEasing)

    val targetShapeValues = when (pagerState.currentPage % 3) {
        0 -> listOf(50f, 50f, 50f, 50f)
        1 -> listOf(26f, 26f, 26f, 26f)
        else -> listOf(18f, 50f, 18f, 50f)
    }

    val animatedTopStart by animateFloatAsState(targetShapeValues[0], morphAnimationSpec, label = "TopStart")
    val animatedTopEnd by animateFloatAsState(targetShapeValues[1], morphAnimationSpec, label = "TopEnd")
    val animatedBottomStart by animateFloatAsState(targetShapeValues[2], morphAnimationSpec, label = "BottomStart")
    val animatedBottomEnd by animateFloatAsState(targetShapeValues[3], morphAnimationSpec, label = "BottomEnd")

    val animatedRotation by animateFloatAsState(
        targetValue = pagerState.currentPage * 360f,
        animationSpec = rotationAnimationSpec,
        label = "Rotation"
    )

    val shape = RoundedCornerShape(
        topEnd = 38.dp,
        topStart = 38.dp,
        bottomEnd = 0.dp,
        bottomStart = 0.dp
    )

    Surface(
        modifier = modifier.shadow(elevation = 8.dp, shape = shape, clip = true),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = shape
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 14.dp)
        ) {
            val animatedProgress by animateFloatAsState(
                targetValue = (pagerState.currentPage + 1f) / pagerState.pageCount,
                animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
                label = "progress"
            )
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier.fillMaxWidth().height(3.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedContent(
                    targetState = pagerState.currentPage,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 16.dp),
                    transitionSpec = {
                        if (targetState > initialState) {
                            (slideInVertically { height -> height } + fadeIn()).togetherWith(slideOutVertically { height -> -height } + fadeOut())
                        } else {
                            (slideInVertically { height -> -height } + fadeIn()).togetherWith(slideOutVertically { height -> height } + fadeOut())
                        }.using(SizeTransform(clip = false))
                    },
                    label = "StepTextAnimation"
                ) { targetPage ->
                    if (targetPage == 0) {
                        Text(
                            text = "Let's Go!",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onBackClicked,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Step $targetPage of ${pagerState.pageCount - 1}",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                val isLastPage = pagerState.currentPage == pagerState.pageCount - 1
                val fabAlpha by animateFloatAsState(if (isNextEnabled || isLastPage) 1f else 0.4f, label = "fab_alpha")

                AnimatedContent(
                    targetState = isLastPage,
                    label = "FabOrExtended",
                    transitionSpec = {
                        fadeIn(animationSpec = tween(220, delayMillis = 90)) togetherWith fadeOut(animationSpec = tween(90))
                    }
                ) { isFinish ->
                    if (isFinish) {
                        ExtendedFloatingActionButton(
                            onClick = onFinishClicked,
                            text = { Text("Start Listening") },
                            icon = { Icon(Icons.Default.Check, contentDescription = "Finish") },
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            elevation = FloatingActionButtonDefaults.elevation(0.dp)
                        )
                    } else {
                        FloatingActionButton(
                            onClick = { if (isNextEnabled) onNextClicked() },
                            shape = RoundedCornerShape(
                                topStartPercent = animatedTopStart.toInt(),
                                topEndPercent = animatedTopEnd.toInt(),
                                bottomStartPercent = animatedBottomStart.toInt(),
                                bottomEndPercent = animatedBottomEnd.toInt()
                            ),
                            elevation = FloatingActionButtonDefaults.elevation(0.dp),
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .rotate(animatedRotation)
                                .graphicsLayer { alpha = fabAlpha }
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "Next",
                                modifier = Modifier.rotate(-animatedRotation)
                            )
                        }
                    }
                }
            }
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\onboarding\OnboardingScreen.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\player\AndroidMusicVideo.kt =====
package com.deep.musicplayer.ui.player

import android.view.TextureView
import android.view.ViewGroup
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import kotlin.math.roundToInt

/**
 * Transparent video layer. Draw your artwork BEHIND it: while loading (or if the video is
 * unavailable) the artwork stays visible, and the video fades in once the first frame renders.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun AndroidMusicVideo(
    videoId: String,
    fit: Boolean,
    onRenderedChanged: (Boolean) -> Unit,
    modifier: Modifier,
    priority: Int = 1,
    onStatusChanged: (MusicVideoEngine.Status) -> Unit = {},
) {
    var view by remember { mutableStateOf<TextureView?>(null) }
    DisposableEffect(view, videoId, priority) {
        val target = view
        val release =
            if (target != null && videoId.isNotBlank()) MusicVideoEngine.claim(target, priority) else null
        onDispose { release?.invoke() }
    }

    val frameOn by MusicVideoEngine.frameOn.collectAsStateWithLifecycle()
    val aspect by MusicVideoEngine.aspect.collectAsStateWithLifecycle()
    val playing by MusicVideoEngine.playing.collectAsStateWithLifecycle()
    val status by MusicVideoEngine.status.collectAsStateWithLifecycle()
    val shownVideoId by MusicVideoEngine.shownVideoId.collectAsStateWithLifecycle()
    val rendered = view != null && (
        frameOn === view ||
            (status == MusicVideoEngine.Status.READY && shownVideoId == videoId)
        )

    val awake = rendered && playing
    LaunchedEffect(view, awake) { view?.keepScreenOn = awake }

    val reportRendered by rememberUpdatedState(onRenderedChanged)
    LaunchedEffect(rendered) { reportRendered(rendered) }
    DisposableEffect(Unit) { onDispose { reportRendered(false) } }

    val reportStatus by rememberUpdatedState(onStatusChanged)
    LaunchedEffect(status) { reportStatus(status) }

    val alpha by animateFloatAsState(
        targetValue = if (rendered) 1f else 0f,
        animationSpec = tween(durationMillis = 320),
        label = "musicVideoAlpha",
    )

    Box(modifier.clipToBounds(), contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { context ->
                TextureView(context).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    isOpaque = false
                    this.alpha = 0f
                    view = this
                }
            },
            update = { it.alpha = alpha },
            onRelease = { if (view === it) view = null },
            modifier = Modifier.layout { measurable, constraints ->
                val width = constraints.maxWidth
                val height = if (constraints.hasBoundedHeight) {
                    constraints.maxHeight
                } else {
                    (width / aspect).roundToInt()
                }
                val boundsAspect = width.toFloat() / height.coerceAtLeast(1)
                val wider = boundsAspect > aspect
                val (w, h) = if (wider == fit) {
                    (height * aspect).roundToInt() to height
                } else {
                    width to (width / aspect).roundToInt()
                }
                val placeable = measurable.measure(Constraints.fixed(w.coerceAtLeast(1), h.coerceAtLeast(1)))
                layout(width, height) {
                    placeable.place((width - w) / 2, (height - h) / 2)
                }
            },
        )
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\player\AndroidMusicVideo.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\player\ApplePlayer.kt =====
package com.deep.musicplayer.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stars
import com.deep.musicplayer.BestPartCalculator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.deep.musicplayer.AppleMusicSlider
import com.deep.musicplayer.Track

private fun formatPlayerTime(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format("%d:%02d", minutes, seconds)
}

val ApplePlayerBackgroundGradient = Brush.linearGradient(
    colors = listOf(
        Color(0xFFFFCF71),
        Color(0xFFF37550),
        Color(0xFFC73646)
    )
)

val AppleCardBackground = Color(0xFF1E1C2A).copy(alpha = 0.92f)
val AppleRed = Color(0xFFFA233B)

@Composable
fun ApplePlayer(
    track: Track?,
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    isLoading: Boolean,
    canSkipPrevious: Boolean,
    canSkipNext: Boolean,
    isLiked: Boolean,
    shuffleModeEnabled: Boolean,
    repeatMode: Int,
    onSeek: (Long) -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onCollapse: () -> Unit,
    onLikeClick: () -> Unit,
    onShuffleClick: () -> Unit,
    onRepeatClick: () -> Unit,
    onOpenLyrics: () -> Unit = {}
) {
    Box(modifier = Modifier.fillMaxSize()) {
        // Liquid Glass Blur Artwork Background
        val artworkUrl = track?.thumbnailUrl
        if (!artworkUrl.isNullOrBlank()) {
            Box(Modifier.fillMaxSize()) {
                AsyncImage(
                    model = artworkUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .scale(1.2f)
                        .blur(80.dp)
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                )
                Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
            }
        } else {
            Box(modifier = Modifier.fillMaxSize().background(ApplePlayerBackgroundGradient))
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onCollapse) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "Collapse",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }

                Text(
                    text = "Now Playing",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )

                IconButton(onClick = {}) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "More",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Floating Card Layer
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(bottom = 16.dp)
                    .clip(RoundedCornerShape(32.dp))
                    .background(AppleCardBackground)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Album Art
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .shadow(16.dp, RoundedCornerShape(20.dp))
                            .clip(RoundedCornerShape(20.dp))
                            .clickable(onClick = onOpenLyrics)
                    ) {
                        AsyncImage(
                            model = track?.thumbnailUrl,
                            contentDescription = track?.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    // Title & Artist
                    Text(
                        text = track?.title ?: "Not Playing",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = track?.artist ?: "Unknown Artist",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.weight(1f))

                    // Transport Controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        IconButton(onClick = onPrevious, enabled = canSkipPrevious) {
                            Icon(
                                imageVector = Icons.Default.SkipPrevious,
                                contentDescription = "Previous",
                                tint = if (canSkipPrevious) Color.White else Color.White.copy(alpha = 0.3f),
                                modifier = Modifier.size(36.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(32.dp))

                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .shadow(12.dp, CircleShape, spotColor = AppleRed)
                                .clip(CircleShape)
                                .background(AppleRed)
                                .clickable(onClick = onPlayPause),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isPlaying && !isLoading) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = Color.White,
                                modifier = Modifier.size(36.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(32.dp))

                        IconButton(onClick = onNext, enabled = canSkipNext) {
                            Icon(
                                imageVector = Icons.Default.SkipNext,
                                contentDescription = "Next",
                                tint = if (canSkipNext) Color.White else Color.White.copy(alpha = 0.3f),
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    // Progress Bar
                    AppleMusicSlider(
                        currentValue = positionMs.toFloat(),
                        totalValue = durationMs.toFloat(),
                        onSeek = { newPos -> onSeek(newPos.toLong()) },
                        isPlaying = isPlaying,
                        isWavy = true,
                        activeColor = AppleRed,
                        inactiveColor = Color.White.copy(alpha = 0.2f)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = formatPlayerTime(positionMs), fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
                        Text(text = formatPlayerTime(durationMs), fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
                    }
                }
            }

            // Bottom Action Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onShuffleClick) {
                    Icon(
                        imageVector = Icons.Default.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (shuffleModeEnabled) AppleRed else Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.size(24.dp)
                    )
                }

                IconButton(onClick = onLikeClick) {
                    Icon(
                        imageVector = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Like",
                        tint = if (isLiked) AppleRed else Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.size(24.dp)
                    )
                }

                IconButton(onClick = onRepeatClick) {
                    Icon(
                        imageVector = when (repeatMode) {
                            2 -> Icons.Default.RepeatOne
                            else -> Icons.Default.Repeat
                        },
                        contentDescription = "Repeat",
                        tint = if (repeatMode > 0) AppleRed else Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.size(24.dp)
                    )
                }

                IconButton(onClick = {
                    val bestPartMs = track?.let { BestPartCalculator.calculateBestPartMs(it) } ?: 0L
                    if (bestPartMs > 0L) {
                        onSeek(bestPartMs)
                    }
                }) {
                    Icon(
                        imageVector = Icons.Default.Stars,
                        contentDescription = "Best Part",
                        tint = AppleRed,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\player\ApplePlayer.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\player\ArcProgressBarWide.kt =====
package com.deep.musicplayer.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ArcProgressBarWide(
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    onSeekFinished: () -> Unit,
    modifier: Modifier = Modifier,
    trackColor: Color = Color.White.copy(alpha = 0.15f),
    activeColor: Color = Color.White,
    dotColor: Color = Color.White
) {
    val progress = remember(positionMs, durationMs) {
        if (durationMs > 0) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    }
    val startAngle = 200f
    val sweepAngle = -160f

    var isDragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(0f) }

    val activeProgress = if (isDragging) dragProgress else progress

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures(onPress = { offset ->
                    isDragging = true
                    val center = Offset(size.width / 2f, size.height + 80.dp.toPx())
                    val frac = arcFraction(offset, center, startAngle, sweepAngle)
                    dragProgress = frac
                    onSeek((frac * durationMs).toLong())
                    tryAwaitRelease()
                    isDragging = false
                    onSeekFinished()
                })
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        val center = Offset(size.width / 2f, size.height + 80.dp.toPx())
                        dragProgress = arcFraction(offset, center, startAngle, sweepAngle)
                        onSeek((dragProgress * durationMs).toLong())
                    },
                    onDrag = { change, _ ->
                        val center = Offset(size.width / 2f, size.height + 80.dp.toPx())
                        dragProgress = arcFraction(change.position, center, startAngle, sweepAngle)
                        onSeek((dragProgress * durationMs).toLong())
                    },
                    onDragEnd = {
                        isDragging = false
                        onSeekFinished()
                    },
                    onDragCancel = {
                        isDragging = false
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val centerX = w / 2f
            val centerY = h + 80.dp.toPx()
            val center = Offset(centerX, centerY)
            val radius = w * 0.52f
            val sw = 3.dp.toPx()
            val topLeft = Offset(centerX - radius, centerY - radius)
            val arcSize = Size(radius * 2f, radius * 2f)

            // Inactive track
            drawArc(
                color = trackColor,
                startAngle = startAngle,
                sweepAngle = sweepAngle,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = sw, cap = StrokeCap.Round)
            )

            // Active progress
            val activeSweep = sweepAngle * activeProgress
            if (activeProgress > 0.001f) {
                drawArc(
                    color = activeColor,
                    startAngle = startAngle,
                    sweepAngle = activeSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = sw, cap = StrokeCap.Round)
                )
            }

            // Scrubber dot
            val dotDeg = startAngle + activeSweep
            val dotRad = Math.toRadians(dotDeg.toDouble())
            val dotX = center.x + radius * cos(dotRad).toFloat()
            val dotY = center.y + radius * sin(dotRad).toFloat()
            val dot = Offset(dotX, dotY)

            // Glow ring around dot
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        dotColor.copy(alpha = 0.25f),
                        Color.Transparent
                    ),
                    center = dot,
                    radius = 16.dp.toPx()
                ),
                center = dot,
                radius = 16.dp.toPx()
            )

            // Solid dot core
            drawCircle(color = dotColor, radius = 6.dp.toPx(), center = dot)

            // White inner highlight
            drawCircle(
                color = Color.White.copy(alpha = 0.7f),
                radius = 2.5.dp.toPx(),
                center = dot
            )
        }
    }
}

private fun arcFraction(
    offset: Offset,
    center: Offset,
    startAngle: Float,
    sweepAngle: Float
): Float {
    val dx = offset.x - center.x
    val dy = offset.y - center.y
    var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
    if (deg < 0f) deg += 360f

    val absSweep = abs(sweepAngle)
    var relative = startAngle - deg
    if (relative < 0f) relative += 360f

    return if (relative > absSweep) {
        if (relative - absSweep > (360f - absSweep) / 2f) 0f else 1f
    } else {
        (relative / absSweep).coerceIn(0f, 1f)
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\player\ArcProgressBarWide.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\player\AtmosphericBackground.kt =====
package com.deep.musicplayer.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * AtmosphericBackground - Fluid Animated Color Mesh Background
 */
@Composable
fun AtmosphericBackground(
    primaryColor: Color = Color(0xFFFA2D48),
    secondaryColor: Color = Color(0xFF1B1C22),
    modifier: Modifier = Modifier
) {
    val animatedPrimary by animateColorAsState(
        targetValue = primaryColor,
        animationSpec = tween(1000),
        label = "animPrimary"
    )
    val animatedSecondary by animateColorAsState(
        targetValue = secondaryColor,
        animationSpec = tween(1000),
        label = "animSecondary"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        animatedPrimary.copy(alpha = 0.50f),
                        animatedSecondary.copy(alpha = 0.85f),
                        Color(0xFF0A0A0C)
                    )
                )
            )
    )
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\player\AtmosphericBackground.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\player\CanvasArtworkPlayer.kt =====
package com.deep.musicplayer.ui.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.SurfaceTexture
import android.os.Build
import android.util.Log
import android.view.TextureView
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.io.File
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

private const val TAG = "CanvasArtworkPlayer"
private const val REPAINT_TIMEOUT_MS = 700L
private const val FRAME_CAPTURE_PX = 128

enum class CanvasContentMode { CROP, FIT_PORTRAIT }

data class CanvasArtwork(
    val url: String,
    val fallbackUrl: String? = null
)

object CanvasPlaybackLimits {
    @Volatile
    var maxFrameRate: Int? = null
}

@OptIn(UnstableApi::class)
object CanvasCache {
    private const val MAX_CACHE_SIZE = 100 * 1024 * 1024L // 100 MB disk cache for canvas videos
    private var simpleCache: SimpleCache? = null

    @Synchronized
    fun getCache(context: Context): SimpleCache {
        if (simpleCache == null) {
            val cacheDir = File(context.cacheDir, "canvas_video_cache")
            val evictor = LeastRecentlyUsedCacheEvictor(MAX_CACHE_SIZE)
            val databaseProvider = StandaloneDatabaseProvider(context)
            simpleCache = SimpleCache(cacheDir, evictor, databaseProvider)
        }
        return simpleCache!!
    }

    fun dataSourceFactory(context: Context): DataSource.Factory {
        val upstreamFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
            .setConnectTimeoutMs(8000)
            .setReadTimeoutMs(8000)
        val cache = getCache(context)
        return CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }
}

@Composable
fun rememberIsForeground(): Boolean {
    val lifecycleOwner = LocalLifecycleOwner.current
    var isForeground by remember { mutableStateOf(true) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START || event == Lifecycle.Event.ON_RESUME) {
                isForeground = true
            } else if (event == Lifecycle.Event.ON_STOP || event == Lifecycle.Event.ON_PAUSE) {
                isForeground = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    return isForeground
}

/**
 * CanvasArtworkPlayer - Looping Full-Bleed Animated Video Artwork Player
 * Renders looping .mp4 or .m3u8 canvas artwork over cover art with bottom gradient dissolve.
 */
@OptIn(UnstableApi::class)
@Composable
fun CanvasArtworkPlayer(
    canvas: CanvasArtwork,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    contentMode: CanvasContentMode = CanvasContentMode.CROP,
    alignPortraitTop: Boolean = false,
    onAspectRatioChanged: (Float) -> Unit = {},
    portraitRevealBounds: IntSize = IntSize.Zero,
    presentationAlpha: () -> Float = { 1f },
    onRenderedChanged: (Boolean) -> Unit = {},
    onFrameCaptured: (ImageBitmap) -> Unit = {},
    refreshFrameEveryMs: Long? = 3000L,
    frameCapturePx: Int = FRAME_CAPTURE_PX,
    onCoverChanged: (Float) -> Unit = {},
    bottomFade: Float = 0.35f,
    bottomFadeEndPx: Float? = null,
    pausedForTransition: Boolean = false,
) {
    val context = LocalContext.current

    var url by remember(canvas) { mutableStateOf(canvas.url) }
    var rendered by remember(canvas) { mutableStateOf(false) }
    var clipAspect by remember(canvas) { mutableFloatStateOf(0f) }
    var bounds by remember { mutableStateOf(IntSize.Zero) }
    var textureView by remember(canvas) { mutableStateOf<TextureView?>(null) }
    var frameTick by remember(canvas) { mutableIntStateOf(0) }
    var surfaceGeneration by remember(canvas) { mutableIntStateOf(0) }

    val currentContentMode by rememberUpdatedState(contentMode)
    val currentAlignPortraitTop by rememberUpdatedState(alignPortraitTop)
    val currentPresentationAlpha by rememberUpdatedState(presentationAlpha)
    val reportAspect by rememberUpdatedState(onAspectRatioChanged)

    val player = remember {
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(CanvasCache.dataSourceFactory(context)),
            )
            .build()
            .apply {
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ONE
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .apply { CanvasPlaybackLimits.maxFrameRate?.let(::setMaxVideoFrameRate) }
                    .build()
            }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                val width = videoSize.width * videoSize.pixelWidthHeightRatio
                val aspect = if (width.isFinite() && width > 0f && videoSize.height > 0) {
                    width / videoSize.height
                } else 0f
                if (aspect != clipAspect) rendered = false
                clipAspect = aspect
                reportAspect(aspect)
                textureView?.applyContentTransform(clipAspect, currentContentMode, currentAlignPortraitTop)
            }

            override fun onPlayerError(error: PlaybackException) {
                val alternate = canvas.fallbackUrl
                if (alternate != null && alternate != url) {
                    url = alternate
                } else {
                    rendered = false
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(url) {
        rendered = false
        clipAspect = 0f
        reportAspect(0f)
        val item = MediaItem.Builder().setUri(url)
        mimeTypeOf(url)?.let { item.setMimeType(it) }
        player.setMediaItem(item.build())
        player.prepare()
    }

    val foreground = rememberIsForeground()
    LaunchedEffect(foreground, isPlaying, pausedForTransition) {
        player.playWhenReady = foreground && isPlaying && !pausedForTransition
    }

    LaunchedEffect(surfaceGeneration) {
        if (surfaceGeneration == 0) return@LaunchedEffect
        rendered = false
        val before = frameTick
        if (player.playbackState != Player.STATE_IDLE) {
            player.seekTo(player.currentPosition)
        }
        delay(REPAINT_TIMEOUT_MS)
        if (frameTick == before) {
            rendered = false
        }
    }

    val reportRendered by rememberUpdatedState(onRenderedChanged)
    LaunchedEffect(rendered) {
        reportRendered(rendered)
        if (!rendered) return@LaunchedEffect
        withFrameMillis { }
        val view = textureView ?: return@LaunchedEffect
        val bitmap = view.captureAt(frameCapturePx, clipAspect, contentMode, alignPortraitTop)
        if (bitmap != null) {
            onFrameCaptured(bitmap.asImageBitmap())
        }
    }

    LaunchedEffect(rendered, refreshFrameEveryMs, frameCapturePx, clipAspect, contentMode, alignPortraitTop) {
        val interval = refreshFrameEveryMs ?: return@LaunchedEffect
        if (!rendered) return@LaunchedEffect
        while (isActive) {
            delay(interval)
            val view = textureView ?: continue
            val bitmap = view.captureAt(frameCapturePx, clipAspect, contentMode, alignPortraitTop)
            if (bitmap != null) {
                onFrameCaptured(bitmap.asImageBitmap())
            }
        }
    }

    val alpha by animateFloatAsState(
        targetValue = if (rendered) 1f else 0f,
        animationSpec = tween(durationMillis = 320),
        label = "canvasAlpha",
    )

    val reportCover by rememberUpdatedState(onCoverChanged)
    LaunchedEffect(Unit) {
        snapshotFlow { alpha * currentPresentationAlpha() }.collect { reportCover(it) }
    }
    DisposableEffect(Unit) {
        onDispose {
            reportRendered(false)
            reportCover(0f)
            reportAspect(0f)
        }
    }

    AndroidView(
        factory = { viewContext ->
            val texture = TextureView(viewContext).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                isOpaque = false
                this.alpha = 0f
                player.setVideoTextureView(this)

                val delegate = surfaceTextureListener
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    private var replacing = false

                    override fun onSurfaceTextureAvailable(
                        surface: SurfaceTexture,
                        width: Int,
                        height: Int,
                    ) {
                        delegate?.onSurfaceTextureAvailable(surface, width, height)
                        if (!replacing) return
                        replacing = false
                        surfaceGeneration++
                    }

                    override fun onSurfaceTextureSizeChanged(
                        surface: SurfaceTexture,
                        width: Int,
                        height: Int,
                    ) {
                        delegate?.onSurfaceTextureSizeChanged(surface, width, height)
                        if (currentContentMode == CanvasContentMode.FIT_PORTRAIT && clipAspect in 0f..1f) {
                            rendered = false
                        }
                    }

                    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                        replacing = true
                        rendered = false
                        return delegate?.onSurfaceTextureDestroyed(surface) ?: true
                    }

                    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
                        delegate?.onSurfaceTextureUpdated(surface)
                        if (!rendered) {
                            val transformed = textureView?.applyContentTransform(
                                clipAspect, currentContentMode, currentAlignPortraitTop,
                            ) == true
                            val portrait = currentContentMode == CanvasContentMode.FIT_PORTRAIT &&
                                clipAspect > 0f && clipAspect < 1f
                            val view = textureView
                            val layoutReady = !portrait || (view != null && view.width > 0 && view.height > 0)
                            if ((currentContentMode == CanvasContentMode.CROP || transformed) && layoutReady) {
                                rendered = true
                                frameTick++
                            }
                        }
                    }
                }
            }
            textureView = texture

            FadingBottomFrame(viewContext).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                addView(texture)
            }
        },
        update = { frame ->
            val view = frame.getChildAt(0) as TextureView
            val applied = frame.applied
            view.alpha = if (contentMode == CanvasContentMode.FIT_PORTRAIT && clipAspect <= 0f) {
                0f
            } else {
                alpha * presentationAlpha()
            }

            if (applied.transformDiffers(clipAspect, contentMode, alignPortraitTop, view.width, view.height)) {
                view.applyContentTransform(clipAspect, contentMode, alignPortraitTop)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (applied.fadeDiffers(bottomFade, bounds, bottomFadeEndPx)) {
                    view.setBottomFade(bottomFade, bounds, bottomFadeEndPx)
                }
            } else {
                frame.fadeFraction = bottomFade
                frame.fadeEndPx = bottomFadeEndPx
            }
        },
        modifier = modifier.onSizeChanged { bounds = it },
    )
}

private fun TextureView.captureAt(
    maxPx: Int,
    clipAspect: Float,
    contentMode: CanvasContentMode,
    alignPortraitTop: Boolean,
): Bitmap? {
    val viewWidth = width
    val viewHeight = height
    if (viewWidth <= 0 || viewHeight <= 0) return null
    val scale = maxPx.toFloat() / maxOf(viewWidth, viewHeight)
    return runCatching {
        val frame = if (scale >= 1f) {
            getBitmap()
        } else {
            getBitmap(
                (viewWidth * scale).roundToInt().coerceAtLeast(1),
                (viewHeight * scale).roundToInt().coerceAtLeast(1),
            )
        } ?: return null
        if (contentMode != CanvasContentMode.FIT_PORTRAIT || clipAspect >= 1f || clipAspect <= 0f) {
            return frame
        }

        val viewAspect = viewWidth.toFloat() / viewHeight
        val contentWidth = if (clipAspect < viewAspect) frame.height * clipAspect else frame.width.toFloat()
        val contentHeight = if (clipAspect < viewAspect) frame.height.toFloat() else frame.width / clipAspect
        val left = ceil((frame.width - contentWidth) / 2f).toInt().coerceIn(0, frame.width - 1)
        val top = if (alignPortraitTop) 0 else
            ceil((frame.height - contentHeight) / 2f).toInt().coerceIn(0, frame.height - 1)
        val right = (frame.width - left).coerceAtLeast(left + 1)
        val bottom = if (alignPortraitTop) contentHeight.toInt().coerceIn(1, frame.height) else
            (frame.height - top).coerceAtLeast(top + 1)
        Bitmap.createBitmap(frame, left, top, right - left, bottom - top)
    }.getOrNull()
}

private fun TextureView.applyContentTransform(
    clipAspect: Float,
    contentMode: CanvasContentMode,
    alignPortraitTop: Boolean,
): Boolean {
    val bounds = IntSize(width, height)
    if (bounds.width <= 0 || bounds.height <= 0 || !clipAspect.isFinite() || clipAspect <= 0f) {
        setTransform(Matrix())
        return false
    }
    val viewAspect = bounds.width.toFloat() / bounds.height
    val pivotX = bounds.width / 2f
    val pivotY = if (alignPortraitTop && contentMode == CanvasContentMode.FIT_PORTRAIT && clipAspect < 1f) {
        0f
    } else bounds.height / 2f
    val matrix = Matrix().apply {
        val fit = contentMode == CanvasContentMode.FIT_PORTRAIT && clipAspect < 1f
        if (fit && clipAspect > viewAspect) {
            setScale(1f, viewAspect / clipAspect, pivotX, pivotY)
        } else if (fit) {
            setScale(clipAspect / viewAspect, 1f, pivotX, pivotY)
        } else if (clipAspect > viewAspect) {
            setScale(clipAspect / viewAspect, 1f, pivotX, pivotY)
        } else {
            setScale(1f, viewAspect / clipAspect, pivotX, pivotY)
        }
    }
    setTransform(matrix)
    return true
}

@RequiresApi(Build.VERSION_CODES.S)
private fun TextureView.setBottomFade(fraction: Float, bounds: IntSize, endPx: Float?) {
    val endY = endPx?.coerceIn(0f, bounds.height.toFloat()) ?: bounds.height.toFloat()
    if (fraction <= 0.001f || endY <= 0f) {
        setRenderEffect(null)
        return
    }
    val gradient = LinearGradient(
        0f,
        endY * (1f - fraction.coerceAtMost(1f)),
        0f,
        endY,
        Color.BLACK,
        Color.TRANSPARENT,
        Shader.TileMode.CLAMP,
    )
    setRenderEffect(
        RenderEffect.createBlendModeEffect(
            RenderEffect.createOffsetEffect(0f, 0f),
            RenderEffect.createShaderEffect(gradient),
            BlendMode.DST_IN,
        ),
    )
}

private class AppliedLook {
    private var aspect = Float.NaN
    private var mode: CanvasContentMode? = null
    private var alignTop = false
    private var width = -1
    private var height = -1

    private var fade = Float.NaN
    private var fadeBounds = IntSize(-1, -1)
    private var fadeEnd: Float? = Float.NaN

    fun transformDiffers(
        clipAspect: Float,
        contentMode: CanvasContentMode,
        alignPortraitTop: Boolean,
        viewWidth: Int,
        viewHeight: Int,
    ): Boolean {
        if (clipAspect == aspect && contentMode == mode && alignPortraitTop == alignTop &&
            viewWidth == width && viewHeight == height
        ) return false
        aspect = clipAspect
        mode = contentMode
        alignTop = alignPortraitTop
        width = viewWidth
        height = viewHeight
        return true
    }

    fun fadeDiffers(fraction: Float, bounds: IntSize, endPx: Float?): Boolean {
        if (fraction == fade && bounds == fadeBounds && endPx == fadeEnd) return false
        fade = fraction
        fadeBounds = bounds
        fadeEnd = endPx
        return true
    }
}

private class FadingBottomFrame(context: Context) : FrameLayout(context) {
    val applied = AppliedLook()

    var fadeFraction: Float = 0f
        set(value) {
            val clamped = value.coerceIn(0f, 1f)
            if (clamped == field) return
            field = clamped
            gradient = null
            invalidate()
        }

    var fadeEndPx: Float? = null
        set(value) {
            if (value == field) return
            field = value
            gradient = null
            invalidate()
        }

    private val maskPaint = Paint().apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }
    private var gradient: LinearGradient? = null
    private var gradientHeight = 0

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        gradient = null
    }

    override fun dispatchDraw(canvas: Canvas) {
        val fade = fadeFraction
        val endY = fadeEndPx?.coerceIn(0f, height.toFloat()) ?: height.toFloat()
        if (fade <= 0.001f || endY <= 0f) {
            super.dispatchDraw(canvas)
            return
        }
        val shader = gradient?.takeIf { gradientHeight == height } ?: LinearGradient(
            0f,
            endY * (1f - fade),
            0f,
            endY,
            Color.BLACK,
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP,
        ).also {
            gradient = it
            gradientHeight = height
        }
        maskPaint.shader = shader
        val layer = canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
        super.dispatchDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), maskPaint)
        canvas.restoreToCount(layer)
    }
}

private fun mimeTypeOf(url: String): String? {
    val path = url.substringBefore('?').lowercase(Locale.ROOT)
    return when {
        path.endsWith(".m3u8") -> MimeTypes.APPLICATION_M3U8
        path.endsWith(".mp4") -> MimeTypes.VIDEO_MP4
        else -> null
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\player\CanvasArtworkPlayer.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\player\CanvasMetadataSanitizer.kt =====
package com.deep.musicplayer.ui.player

import java.util.Locale

data class CleanCanvasMeta(
    val title: String,
    val primaryArtist: String,
    val rawTitle: String,
)

object CanvasMetadataSanitizer {

    private val LABEL_OR_CHANNEL_REGEX = Regex(
        """(?i)\b(t-series|zee music|sony music|saregama|tips official|yrf|yash raj|speed records|desi melodies|white hill|vevo|official|records|music company|entertainment|various artists|unknown artist|youtube music)\b"""
    )

    private val BRACKETS_REGEX = Regex("""\([^)]*\)|\[[^\]]*\]|\{[^}]*\}""")
    private val NOISE_TAIL_REGEX = Regex(
        """(?i)\b(official\s*(music\s*)?(video|audio|lyric|visualizer|mv)|full\s*(song|video|audio)|lyric\s*video|lyrical|4k|hd|remastered|audio\s*only|slowed|reverb|sped\s*up|feat\.?|ft\.?|prod\.?\s*by)\b.*"""
    )
    private val ARTIST_SPLIT_REGEX = Regex("""(?i)\s*(,|&|•|·|\||/|feat\.?|ft\.?|with|\bx\b|×)\s*""")

    fun sanitize(rawTitle: String, rawArtist: String): CleanCanvasMeta {
        var title = rawTitle.trim()
        var artist = rawArtist
            .replace(Regex("""(?i)\s*-\s*topic$"""), "")
            .replace(Regex("""(?i)vevo$"""), "")
            .trim()

        // Drop pipe-separated channel/movie suffixes like "Song | Movie | Label"
        if (title.contains("|")) {
            title = title.substringBefore("|").trim()
        }
        if (title.contains("//")) {
            title = title.substringBefore("//").trim()
        }

        // If artist is blank or a record label/channel, check if title is formatted as "Artist - Song"
        val artistIsUnusable = artist.isBlank() || LABEL_OR_CHANNEL_REGEX.containsMatchIn(artist)
        if (artistIsUnusable) {
            val dashParts = title.split(Regex("""\s+[-–—]\s+"""), limit = 2)
            if (dashParts.size == 2 && dashParts[0].length in 2..36 && dashParts[1].isNotBlank()) {
                artist = dashParts[0].trim()
                title = dashParts[1].trim()
            } else {
                artist = "" // Better to search by clean title alone than pollute with "T-Series"
            }
        }

        // Strip brackets ("(Official Video)", "(From 'Movie')") and trailing noise
        val cleanedTitle = title
            .replace(BRACKETS_REGEX, " ")
            .replace(NOISE_TAIL_REGEX, " ")
            .replace(Regex("""["'“”‘’]"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .ifBlank { rawTitle.trim() }

        val primaryArtist = artist
            .replace(BRACKETS_REGEX, " ")
            .split(ARTIST_SPLIT_REGEX)
            .firstOrNull { it.isNotBlank() && !LABEL_OR_CHANNEL_REGEX.containsMatchIn(it) }
            ?.trim()
            .orEmpty()

        return CleanCanvasMeta(
            title = cleanedTitle,
            primaryArtist = primaryArtist,
            rawTitle = rawTitle.trim(),
        )
    }

    fun isSameTitle(a: String, b: String): Boolean {
        val na = normalizeForCompare(a)
        val nb = normalizeForCompare(b)
        return na.isNotEmpty() && (na == nb || na.contains(nb) || nb.contains(na))
    }

    private fun normalizeForCompare(s: String): String =
        s.lowercase(Locale.ROOT)
            .replace(BRACKETS_REGEX, "")
            .replace(Regex("""[^a-z0-9]"""), "")
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\player\CanvasMetadataSanitizer.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\player\ChunkedRangeDataSource.kt =====
package com.deep.musicplayer.ui.player

import android.net.Uri
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import kotlinx.coroutines.runBlocking
import java.io.IOException
import kotlin.math.min

data class RefreshedVideoStream(
    val url: String,
    val headers: Map<String, String> = emptyMap()
)

@OptIn(UnstableApi::class)
class ChunkedRangeDataSource(
    private val upstream: HttpDataSource,
    private val chunkSize: Long = DEFAULT_CHUNK_SIZE_BYTES,
    private val onRefreshStream: (suspend (String) -> RefreshedVideoStream?)? = null
) : DataSource {

    companion object {
        const val TAG = "ChunkedRangeDataSource"
        const val DEFAULT_CHUNK_SIZE_BYTES = 2L * 1024L * 1024L // 2 MB for video (avoids ~80 req/min throttling)
        private const val MAX_REFRESH_ATTEMPTS = 2
    }

    private var dataSpec: DataSpec? = null
    private var activeUrl: String = ""
    private var activeHeaders: Map<String, String> = emptyMap()
    private var bytesRemaining: Long = 0
    private var currentChunkRemaining: Long = 0
    private var opened = false
    private var bytesTransferred: Long = 0
    private var refreshAttempts = 0
    private var bytesSinceRefresh = 0L

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        this.dataSpec = dataSpec
        this.activeUrl = dataSpec.uri.toString()
        this.activeHeaders = dataSpec.httpRequestHeaders
        bytesRemaining = dataSpec.length
        bytesTransferred = 0
        refreshAttempts = 0
        bytesSinceRefresh = 0L
        return openNextChunk(dataSpec)
    }

    private fun openNextChunk(originalSpec: DataSpec): Long {
        while (true) {
            val position = originalSpec.position + bytesTransferred
            val length = if (originalSpec.length == C.LENGTH_UNSET.toLong()) {
                C.LENGTH_UNSET.toLong()
            } else {
                originalSpec.length - bytesTransferred
            }

            val chunkLength = if (length == C.LENGTH_UNSET.toLong()) {
                chunkSize
            } else {
                min(chunkSize, length)
            }

            var chunkSpec = originalSpec.buildUpon()
                .setUri(Uri.parse(activeUrl))
                .setPosition(position)
                .setLength(chunkLength)

            if (activeHeaders.isNotEmpty()) {
                chunkSpec.setHttpRequestHeaders(activeHeaders)
            }
            val spec = chunkSpec.build()

            try {
                val openedLength = upstream.open(spec)
                currentChunkRemaining = openedLength
                opened = true
                return if (length == C.LENGTH_UNSET.toLong()) openedLength else length
            } catch (e: HttpDataSource.InvalidResponseCodeException) {
                if (e.responseCode == 403 || e.responseCode == 410 || e.responseCode == 400) {
                    val code = e.responseCode
                    val msg = e.message
                    val headersCopy = e.headerFields
                    closeCurrentChunk()

                    val currentItag = runCatching { Uri.parse(activeUrl).getQueryParameter("itag") }.getOrNull()

                    if (refreshAttempts < MAX_REFRESH_ATTEMPTS && onRefreshStream != null) {
                        refreshAttempts++
                        Log.w(TAG, "Chunk HTTP $code at byte $position (itag=$currentItag) — refreshing (attempt $refreshAttempts)")
                        val refreshed = runCatching { runBlocking { onRefreshStream(activeUrl) } }.getOrNull()
                        val refreshedItag = refreshed?.url?.let { runCatching { Uri.parse(it).getQueryParameter("itag") }.getOrNull() }

                        // Only swap in-place if the byte layout (itag) matches; otherwise let ExoPlayer switch candidate cleanly
                        val sameFormat = currentItag.isNullOrBlank() || refreshedItag == currentItag
                        if (refreshed != null && refreshed.url.isNotBlank() && sameFormat) {
                            activeUrl = refreshed.url
                            if (refreshed.headers.isNotEmpty()) {
                                activeHeaders = refreshed.headers
                            }
                            bytesSinceRefresh = 0L
                            continue
                        }
                    }

                    throw HttpDataSource.InvalidResponseCodeException(
                        code,
                        msg,
                        null,
                        headersCopy,
                        spec,
                        Util.EMPTY_BYTE_ARRAY,
                    )
                }
                throw e
            } catch (e: Exception) {
                throw e
            }
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (currentChunkRemaining == 0L) {
            closeCurrentChunk()
            if (bytesRemaining != C.LENGTH_UNSET.toLong() && bytesRemaining <= 0) {
                return C.RESULT_END_OF_INPUT
            }
            openNextChunk(dataSpec!!)
        }

        val bytesToRead = min(length.toLong(), currentChunkRemaining).toInt()
        val bytesRead = upstream.read(buffer, offset, bytesToRead)
        if (bytesRead == C.RESULT_END_OF_INPUT) {
            if (bytesRemaining == C.LENGTH_UNSET.toLong()) {
                return C.RESULT_END_OF_INPUT
            }
            throw IOException("Unexpected end of input")
        }

        currentChunkRemaining -= bytesRead
        bytesTransferred += bytesRead
        bytesSinceRefresh += bytesRead
        if (refreshAttempts > 0 && bytesSinceRefresh >= 512L * 1024L) {
            refreshAttempts = 0
        }

        if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            bytesRemaining -= bytesRead
        }

        return bytesRead
    }

    private fun closeCurrentChunk() {
        if (opened) {
            runCatching { upstream.close() }
            opened = false
        }
    }

    override fun getUri(): Uri? = if (activeUrl.isNotBlank()) Uri.parse(activeUrl) else upstream.uri

    override fun close() {
        closeCurrentChunk()
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\player\ChunkedRangeDataSource.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\player\FluidBackground.kt =====
package com.deep.musicplayer.ui.player

import androidx.compose.animation.animateColor
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

@Composable
fun FluidBackground(
    primaryColor: Color = Color(0xFFFA2D48),
    secondaryColor: Color = Color(0xFF001F3F),
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "fluid_bg")

    val color1 by infiniteTransition.animateColor(
        initialValue = primaryColor.copy(alpha = 0.65f),
        targetValue = secondaryColor.copy(alpha = 0.85f),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "color1"
    )

    val color2 by infiniteTransition.animateColor(
        initialValue = secondaryColor.copy(alpha = 0.85f),
        targetValue = Color.Black,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "color2"
    )

    val twinkleAlpha by infiniteTransition.animateFloat(
        initialValue = 0.15f,
        targetValue = 0.55f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "twinkle"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(color1, color2)
                )
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primaryColor.copy(alpha = twinkleAlpha),
                            Color.Transparent
                        ),
                        radius = 800f
                    )
                )
        )
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\player\FluidBackground.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\player\LoopingVideoCanvas.kt =====
package com.deep.musicplayer.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.net.Uri
import android.os.Build
import android.util.Log
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.deep.musicplayer.MainActivity
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking

enum class VideoScaleMode(
    val shortLabel: String,
    val title: String,
    val subtitle: String,
) {
    FIT("Fit", "Original (Fit)", "Full video frame with zero crop or skew"),
    FILL("Fill", "Zoom to Fill", "Fills screen cleanly with true aspect ratio"),
    CINEMA_ZOOM("Zoom", "Cinema Zoom (1.3×)", "Removes baked-in black bars on widescreen MVs"),
    RATIO_16_9("16:9", "16:9 Widescreen", "Locks frame to 16:9 proportion"),
    RATIO_4_3("4:3", "4:3 Classic", "Locks frame to 4:3 proportion"),
    STRETCH("Stretch", "Stretch to Screen", "Stretches video to exact screen edges"),
}

@OptIn(UnstableApi::class)
@Composable
fun LoopingVideoCanvas(
    artworkUrl: Any?,
    candidates: List<ResolvedVideoCanvas>,
    selectedQuality: ResolvedVideoCanvas? = null,
    isPlaying: Boolean,
    isVisible: Boolean,
    isInPip: Boolean = false,
    blurArtwork: Boolean = false,
    audioPositionProvider: () -> Long = { 0L },
    scaleMode: VideoScaleMode = VideoScaleMode.FILL,
    onStatusChanged: (String) -> Unit = {},
    onRequestRefreshStreams: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isAppForeground by remember { mutableStateOf(true) }

    val hostActivity = remember(context) { context.findHostActivity() as? MainActivity }
    val isActivityPip = isInPip || hostActivity?.isInPipMode == true || (hostActivity?.isInPictureInPictureMode == true)

    var candidateIndex by remember(candidates, selectedQuality?.url) { mutableIntStateOf(0) }
    var refreshTriggeredForUrl by remember(selectedQuality?.url) { mutableStateOf<String?>(null) }

    val orderedCandidates = remember(candidates, selectedQuality) {
        if (selectedQuality != null) {
            listOf(selectedQuality) + candidates.filter { it.url != selectedQuality.url }
        } else {
            candidates
        }
    }
    val activeCanvas = orderedCandidates.getOrNull(candidateIndex)
    var firstFrameReady by remember(activeCanvas?.url) { mutableStateOf(false) }

    // Smoothly animate blur ON when Video is enabled, and cleanly to 0.dp (sharp) when disabled
    val artworkBlurRadius by animateDpAsState(
        targetValue = if (blurArtwork) 28.dp else 0.dp,
        animationSpec = tween(durationMillis = 280),
        label = "artworkBlurRadius",
    )
    // Subtle dark veil only while blurred behind video so letterboxed MVs stand out cleanly
    val blurredDimAlpha by animateFloatAsState(
        targetValue = if (blurArtwork) 0.36f else 0f,
        animationSpec = tween(durationMillis = 280),
        label = "blurredDimAlpha",
    )

    val useLegacyLowResBlur = blurArtwork && Build.VERSION.SDK_INT < Build.VERSION_CODES.S
    val artworkRequest = remember(artworkUrl, useLegacyLowResBlur) {
        ImageRequest.Builder(context)
            .data(artworkUrl)
            .apply {
                if (useLegacyLowResBlur) size(32)
            }
            .crossfade(220)
            .build()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isAppForeground = true
                Lifecycle.Event.ON_PAUSE -> isAppForeground = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val shouldPlayVideo = activeCanvas != null && isPlaying && isVisible && (isAppForeground || isActivityPip)

    val videoAlpha by animateFloatAsState(
        targetValue = if (firstFrameReady && activeCanvas != null) 1f else 0f,
        animationSpec = tween(380),
        label = "canvasVideoFade",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        // 1. Background Album Art: Sharp when Video is OFF, softly blurred when Video is ON
        AsyncImage(
            model = artworkRequest,
            contentDescription = "Album artwork",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (artworkBlurRadius > 0.dp) {
                        Modifier.blur(
                            radius = artworkBlurRadius,
                            edgeTreatment = BlurredEdgeTreatment.Rectangle,
                        )
                    } else {
                        Modifier
                    }
                ),
        )

        if (blurredDimAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = blurredDimAlpha)),
            )
        }

        // 2. Fresh TextureView + Dedicated Muted ExoPlayer
        if (activeCanvas != null) {
            key(activeCanvas.url) {
                val exoPlayer = remember(activeCanvas.url) {
                    val explicitUa = activeCanvas.headers["User-Agent"]
                    val extraHeaders = activeCanvas.headers.filterKeys { !it.equals("User-Agent", ignoreCase = true) }

                    val baseHttpFactory = DefaultHttpDataSource.Factory()
                        .setAllowCrossProtocolRedirects(true)
                        .setConnectTimeoutMs(8_000)
                        .setReadTimeoutMs(10_000)
                        .apply {
                            if (!explicitUa.isNullOrBlank()) {
                                setUserAgent(explicitUa)
                            }
                            if (extraHeaders.isNotEmpty()) {
                                setDefaultRequestProperties(extraHeaders)
                            }
                        }

                    val refreshId = activeCanvas.videoId ?: candidates.firstOrNull { !it.videoId.isNullOrBlank() }?.videoId
                    val httpFactory = DataSource.Factory {
                        if (activeCanvas.isNativeCanvas) {
                            baseHttpFactory.createDataSource()
                        } else {
                            ChunkedRangeDataSource(
                                upstream = baseHttpFactory.createDataSource(),
                                chunkSize = ChunkedRangeDataSource.DEFAULT_CHUNK_SIZE_BYTES,
                                onRefreshStream = if (!refreshId.isNullOrBlank()) { failedUrl ->
                                    val targetItag = runCatching { Uri.parse(failedUrl).getQueryParameter("itag") }.getOrNull()
                                    runBlocking(Dispatchers.IO) {
                                        val cands = InnerTubeEngine.resolveVideoDetailsWithKind(refreshId)
                                            ?.streams
                                            .orEmpty()
                                            .filterNot { it.url.contains(".m3u8", ignoreCase = true) }

                                        val exact = if (!targetItag.isNullOrBlank()) {
                                            cands.firstOrNull {
                                                runCatching { Uri.parse(it.url).getQueryParameter("itag") }.getOrNull() == targetItag
                                            }
                                        } else {
                                            cands.firstOrNull()
                                        }
                                        exact?.let { RefreshedVideoStream(url = it.url, headers = it.headers) }
                                    }
                                } else null
                            )
                        }
                    }

                    val videoLoadControl = DefaultLoadControl.Builder()
                        .setBufferDurationsMs(
                            /* minBufferMs = */ 20_000,
                            /* maxBufferMs = */ 45_000,
                            /* bufferForPlaybackMs = */ 1_500,
                            /* bufferForPlaybackAfterRebufferMs = */ 3_000,
                        )
                        .build()

                    ExoPlayer.Builder(context)
                        .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
                        .setLoadControl(videoLoadControl)
                        .build()
                        .apply {
                            setAudioAttributes(AudioAttributes.DEFAULT, /* handleAudioFocus = */ false)
                            volume = 0f
                            trackSelectionParameters = trackSelectionParameters
                                .buildUpon()
                                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                                .build()
                            repeatMode = if (activeCanvas.isFullMusicVideo) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE
                            videoScalingMode = C.VIDEO_SCALING_MODE_DEFAULT
                            setMediaItem(MediaItem.fromUri(activeCanvas.url))
                        }
                }

                val latestPlayer by rememberUpdatedState(exoPlayer)
                val latestScaleMode by rememberUpdatedState(scaleMode)
                var boundTextureView by remember { mutableStateOf<TextureView?>(null) }
                var initialAudioSynced by remember(activeCanvas.url) { mutableStateOf(false) }

                DisposableEffect(exoPlayer, boundTextureView) {
                    val tv = boundTextureView
                    if (tv != null) {
                        exoPlayer.setVideoTextureView(tv)
                        applyVideoMatrix(tv, exoPlayer.videoSize, latestScaleMode)
                    }
                    onDispose {
                        if (tv != null) {
                            exoPlayer.clearVideoTextureView(tv)
                        }
                    }
                }

                LaunchedEffect(scaleMode, boundTextureView, exoPlayer) {
                    val tv = boundTextureView ?: return@LaunchedEffect
                    applyVideoMatrix(tv, exoPlayer.videoSize, scaleMode)
                }

                DisposableEffect(exoPlayer, activeCanvas.url) {
                    onStatusChanged("Buffering ${activeCanvas.sourceLabel}")
                    val listener = object : Player.Listener {
                        override fun onPlaybackStateChanged(playbackState: Int) {
                            if (playbackState == Player.STATE_READY &&
                                activeCanvas.isFullMusicVideo &&
                                !initialAudioSynced
                            ) {
                                initialAudioSynced = true
                                val target = audioPositionProvider()
                                val dur = exoPlayer.duration
                                if (target > 2_000L && dur != C.TIME_UNSET && target < dur - 1_500L) {
                                    exoPlayer.seekTo(target)
                                }
                            }
                        }

                        override fun onRenderedFirstFrame() {
                            firstFrameReady = true
                            onStatusChanged(activeCanvas.sourceLabel)
                            boundTextureView?.let { tv ->
                                applyVideoMatrix(tv, latestPlayer.videoSize, latestScaleMode)
                            }
                        }

                        override fun onVideoSizeChanged(videoSize: VideoSize) {
                            boundTextureView?.let { tv ->
                                if (videoSize.width > 0 && videoSize.height > 0) {
                                    applyVideoMatrix(tv, videoSize, latestScaleMode)
                                }
                            }
                        }

                        override fun onPlayerError(error: PlaybackException) {
                            val httpCause = generateSequence<Throwable>(error) { it.cause }
                                .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
                                .firstOrNull()
                            val detail = httpCause?.let { "HTTP ${it.responseCode}" } ?: error.errorCodeName
                            Log.w("LoopingVideoCanvas", "Video error on ${activeCanvas.sourceLabel}: $detail")

                            if ((httpCause?.responseCode == 403 || httpCause?.responseCode == 410) &&
                                refreshTriggeredForUrl != activeCanvas.url &&
                                onRequestRefreshStreams != null
                            ) {
                                refreshTriggeredForUrl = activeCanvas.url
                                onStatusChanged("Refreshing...")
                                onRequestRefreshStreams()
                                return
                            }

                            firstFrameReady = false
                            if (candidateIndex + 1 < orderedCandidates.size) {
                                onStatusChanged("Switching...")
                                candidateIndex += 1
                            } else {
                                onStatusChanged("Video: $detail")
                            }
                        }
                    }

                    exoPlayer.addListener(listener)
                    onDispose {
                        exoPlayer.removeListener(listener)
                    }
                }

                LaunchedEffect(exoPlayer, shouldPlayVideo) {
                    Log.d("VideoDebug", "State -> url=${activeCanvas.url.take(60)} shouldPlay=$shouldPlayVideo state=${exoPlayer.playbackState}")
                    exoPlayer.playWhenReady = shouldPlayVideo
                    if (shouldPlayVideo && (exoPlayer.playbackState == Player.STATE_IDLE || exoPlayer.playbackState == Player.STATE_ENDED)) {
                        exoPlayer.prepare()
                    }
                }

                // Loop 14-second highlight slice for full YouTube music videos OR Sync full Music Video
                LaunchedEffect(exoPlayer, activeCanvas.url, activeCanvas.isFullMusicVideo, shouldPlayVideo) {
                    if (activeCanvas.isNativeCanvas || !shouldPlayVideo) return@LaunchedEffect

                    if (activeCanvas.isFullMusicVideo) {
                        var lastSeekMs = 0L
                        while (true) {
                            val isReady = exoPlayer.playbackState == Player.STATE_READY
                            val dur = exoPlayer.duration
                            val now = System.currentTimeMillis()

                            if (isReady && exoPlayer.isPlaying && dur != C.TIME_UNSET && (now - lastSeekMs) > 1_200L) {
                                val audioPos = audioPositionProvider()
                                if (audioPos in 0L..(dur - 1_000L)) {
                                    val drift = Math.abs(exoPlayer.currentPosition - audioPos)
                                    if (drift > 500L) {
                                        exoPlayer.seekTo(audioPos)
                                        lastSeekMs = now
                                    }
                                }
                            }
                            delay(250L)
                        }
                    } else {
                        var sought = false
                        while (true) {
                            val dur = exoPlayer.duration
                            if (dur != C.TIME_UNSET && dur > 20_000L) {
                                val start = when {
                                    activeCanvas.loopStartMs in 5_000L..(dur - 15_000L) -> activeCanvas.loopStartMs
                                    else -> (dur * 0.25).toLong().coerceAtLeast(12_000L)
                                }
                                val end = (start + activeCanvas.loopDurationMs).coerceAtMost(dur - 2_000L)
                                if (!sought) {
                                    sought = true
                                    exoPlayer.seekTo(start)
                                } else if (exoPlayer.currentPosition >= end || exoPlayer.currentPosition < start - 2_000L) {
                                    exoPlayer.seekTo(start)
                                }
                            }
                            delay(400L)
                        }
                    }
                }

                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).apply {
                            isOpaque = false
                            addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                                applyVideoMatrix(v as TextureView, latestPlayer.videoSize, latestScaleMode)
                            }
                            boundTextureView = this
                        }
                    },
                    update = { tv ->
                        if (boundTextureView !== tv) boundTextureView = tv
                        applyVideoMatrix(tv, latestPlayer.videoSize, latestScaleMode)
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = videoAlpha },
                )
            }
        }
    }
}

private fun applyVideoMatrix(
    view: TextureView,
    videoSize: VideoSize,
    mode: VideoScaleMode,
) {
    val viewW = view.width.toFloat()
    val viewH = view.height.toFloat()
    if (viewW <= 0f || viewH <= 0f) return

    if (mode == VideoScaleMode.STRETCH) {
        view.setTransform(Matrix())
        view.invalidate()
        return
    }

    if (videoSize.width <= 0 || videoSize.height <= 0) return

    val pixelRatio = videoSize.pixelWidthHeightRatio.takeIf { it.isFinite() && it > 0f } ?: 1f
    val naturalRatio = if (videoSize.unappliedRotationDegrees % 180 != 0) {
        videoSize.height.toFloat() / (videoSize.width.toFloat() * pixelRatio)
    } else {
        (videoSize.width.toFloat() * pixelRatio) / videoSize.height.toFloat()
    }
    if (!naturalRatio.isFinite() || naturalRatio <= 0f) return

    val viewRatio = viewW / viewH
    var scaleX = 1f
    var scaleY = 1f

    fun fitRatio(targetRatio: Float) {
        if (targetRatio > viewRatio) {
            scaleX = 1f
            scaleY = viewRatio / targetRatio
        } else {
            scaleX = targetRatio / viewRatio
            scaleY = 1f
        }
    }

    when (mode) {
        VideoScaleMode.FIT -> fitRatio(naturalRatio)

        VideoScaleMode.FILL -> {
            if (naturalRatio > viewRatio) {
                scaleX = naturalRatio / viewRatio
                scaleY = 1f
            } else {
                scaleX = 1f
                scaleY = viewRatio / naturalRatio
            }
        }

        VideoScaleMode.CINEMA_ZOOM -> {
            fitRatio(naturalRatio)
            scaleX *= 1.32f
            scaleY *= 1.32f
        }

        VideoScaleMode.RATIO_16_9 -> fitRatio(16f / 9f)
        VideoScaleMode.RATIO_4_3 -> fitRatio(4f / 3f)
        VideoScaleMode.STRETCH -> Unit
    }

    val matrix = Matrix().apply {
        setScale(scaleX, scaleY, viewW / 2f, viewH / 2f)
    }
    view.setTransform(matrix)
    view.invalidate()
}

private fun Context.findHostActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\player\LoopingVideoCanvas.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\player\MusicVideoEngine.kt =====
@file:OptIn(UnstableApi::class)

package com.deep.musicplayer.ui.player

import android.content.Context
import android.util.Log
import android.view.TextureView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.math.abs

/**
 * A music video's picture: a second ExoPlayer, video only and silent, held to the main player's clock.
 */
@UnstableApi
object MusicVideoEngine {

    private const val TAG = "MusicVideo"

    private const val SEEK_DRIFT_MS = 450L
    private const val IGNORE_DRIFT_MS = 25L
    private const val SYNC_EVERY_MS = 250L
    private const val SEEK_COOLDOWN_MS = 1_500L
    private const val RELEASE_GRACE_MS = 4_000L

    enum class Status { IDLE, LOADING, READY, FAILED }

    private val scope = MainScope()

    private var controller: Player? = null
    private var player: ExoPlayer? = null
    private class Surface(val view: TextureView, val priority: Int)

    private val surfaces = ArrayList<Surface>()
    private fun top(): TextureView? = surfaces.lastOrNull { s -> surfaces.none { it.priority > s.priority } }?.view

    private var loadedId: String? = null
    private var loadJob: Job? = null
    private var syncJob: Job? = null
    private var releaseJob: Job? = null
    private var lastSeekAt = 0L
    private var seekStartedAt = 0L
    private var seekLeadMs = 250L

    private val noPicture = HashSet<String>()

    private val _status = MutableStateFlow(Status.READY)
    val status: StateFlow<Status> = _status.asStateFlow()

    private val _shownVideoId = MutableStateFlow<String?>(null)
    val shownVideoId: StateFlow<String?> = _shownVideoId.asStateFlow()

    private val _frameOn = MutableStateFlow<TextureView?>(null)
    internal val frameOn: StateFlow<TextureView?> = _frameOn.asStateFlow()

    private val _playing = MutableStateFlow(false)
    val playing: StateFlow<Boolean> = _playing.asStateFlow()

    private val _aspect = MutableStateFlow(16f / 9f)
    val aspect: StateFlow<Float> = _aspect.asStateFlow()

    private val _quality = MutableStateFlow(MusicVideoQualityUi())
    val quality: StateFlow<MusicVideoQualityUi> = _quality.asStateFlow()

    fun cleanVideoId(trackId: String): String =
        trackId.removePrefix("yt_").removePrefix("ytid://")

    fun isVideoCapable(trackId: String): Boolean {
        val clean = cleanVideoId(trackId)
        return clean.isNotBlank()
    }

    fun setQuality(height: Int?) {
        _quality.value = _quality.value.copy(held = height)
        val id = loadedId ?: return
        load(id)
    }

    private val controllerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = refresh()
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _playing.value = isPlaying
            sync()
        }
        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) = sync()
        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            lastSeekAt = 0L
            sync()
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onRenderedFirstFrame() {
            _frameOn.value = top()
            _shownVideoId.value = loadedId
            _status.value = Status.READY
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            val width = videoSize.width * videoSize.pixelWidthHeightRatio
            if (width > 0f && videoSize.height > 0) {
                _aspect.value = width / videoSize.height
                _quality.value = _quality.value.copy(activeHeight = videoSize.height)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY && seekStartedAt > 0L) {
                val took = System.currentTimeMillis() - seekStartedAt
                seekLeadMs = ((seekLeadMs + took) / 2).coerceIn(0L, 1_500L)
                seekStartedAt = 0L
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val id = loadedId ?: return
            Log.w(TAG, "video: playback failed: ${error.message}", error)
            noPicture += id
            _status.value = Status.FAILED
            unload()
        }
    }

    fun attach(controller: Player?) {
        if (this.controller === controller) return
        this.controller?.removeListener(controllerListener)
        this.controller = controller
        controller?.addListener(controllerListener)
        _playing.value = controller?.isPlaying == true
        refresh()
    }

    internal fun claim(view: TextureView, priority: Int, videoId: String = ""): () -> Unit {
        releaseJob?.cancel()
        surfaces.removeAll { it.view === view }
        surfaces += Surface(view, priority)
        val app = view.context.applicationContext
        val exo = ensurePlayer(app)
        if (top() === view) {
            _frameOn.value = null
            exo.setVideoTextureView(view)
            repaint()
        }
        refresh()
        return release@{
            val wasTop = top() === view
            surfaces.removeAll { it.view === view }
            if (!wasTop) return@release
            if (_frameOn.value === view) _frameOn.value = null
            val next = top()
            if (next != null) {
                exo.setVideoTextureView(next)
                repaint()
            } else {
                exo.clearVideoTextureView(view)
                releaseJob = scope.launch {
                    delay(RELEASE_GRACE_MS)
                    if (surfaces.isEmpty()) unload()
                }
            }
        }
    }

    private fun ensurePlayer(context: Context): ExoPlayer = player ?: ExoPlayer.Builder(context)
        .build()
        .apply {
            volume = 0f
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                .build()
            addListener(playerListener)
        }
        .also { player = it }

    private fun repaint() {
        val exo = player ?: return
        if (!exo.playWhenReady && exo.playbackState != Player.STATE_IDLE) {
            exo.seekTo(exo.currentPosition)
        }
    }

    private fun wanted(): Song? {
        val song = controller?.currentMediaItem?.toSong() ?: return null
        return song.takeIf {
            it.isVideo && it.videoId !in noPicture && MusicOnlyPlayback.showsPicture(it.videoId)
        }
    }

    private fun refresh() {
        val song = if (surfaces.isEmpty()) null else wanted()
        if (song == null) {
            if (surfaces.isNotEmpty() || wanted()?.videoId != loadedId) unload()
            return
        }
        if (song.videoId == loadedId) {
            startSync()
            return
        }
        load(song.videoId)
    }

    private suspend fun resolve(videoId: String, cap: Int): InnerTubeXResolver.VideoStream? {
        return try {
            InnerTubeXResolver.extractVideo(videoId, cap, emptySet())
        } catch (e: Exception) {
            null
        }
    }

    private fun load(videoId: String) {
        unload()
        loadedId = videoId
        _status.value = Status.LOADING
        loadJob = scope.launch {
            val stream = try {
                resolve(videoId, _quality.value.held ?: 1080)
            } catch (e: Exception) {
                Log.w(TAG, "video: couldn't resolve the picture: ${e.message}")
                if (loadedId == videoId) loadedId = null
                _status.value = Status.FAILED
                return@launch
            }
            if (loadedId != videoId) return@launch
            if (stream == null || stream.url.isBlank()) {
                noPicture += videoId
                loadedId = null
                _status.value = Status.FAILED
                return@launch
            }
            _quality.value = _quality.value.copy(heights = stream.heights, activeHeight = stream.height)
            val exo = player ?: return@launch
            val upstream = DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true)
                .setDefaultRequestProperties(stream.headers)
            val source = ProgressiveMediaSource.Factory(upstream)
                .createMediaSource(MediaItem.fromUri(stream.url))
            val start = controller?.currentPosition?.coerceAtLeast(0L) ?: 0L
            exo.setMediaSource(source, start + seekLeadMs)
            exo.playWhenReady = controller?.isPlaying == true
            exo.prepare()
            lastSeekAt = System.currentTimeMillis()
            seekStartedAt = lastSeekAt
            startSync()
        }
    }

    private fun unload() {
        loadJob?.cancel()
        loadJob = null
        syncJob?.cancel()
        syncJob = null
        loadedId = null
        _shownVideoId.value = null
        _frameOn.value = null
        _status.value = Status.IDLE
        player?.let {
            it.stop()
            it.clearMediaItems()
        }
    }

    private fun startSync() {
        if (syncJob?.isActive == true) return
        syncJob = scope.launch {
            while (isActive) {
                sync()
                delay(SYNC_EVERY_MS)
            }
        }
    }

    private fun sync() {
        val audio = controller ?: return
        val exo = player ?: return
        if (loadedId == null || exo.playbackState == Player.STATE_IDLE || exo.playbackState == Player.STATE_ENDED) return
        val speed = audio.playbackParameters.speed
        val audioPos = audio.currentPosition
        val now = System.currentTimeMillis()
        if (!audio.isPlaying) {
            exo.playWhenReady = false
            setSpeed(exo, speed)
            if (abs(exo.currentPosition - audioPos) > 40L && now - lastSeekAt > 120L) seek(exo, audioPos)
            return
        }
        exo.playWhenReady = true
        if (exo.playbackState == Player.STATE_BUFFERING) return
        val drift = exo.currentPosition - audioPos
        if (abs(drift) > SEEK_DRIFT_MS) {
            if (now - lastSeekAt > SEEK_COOLDOWN_MS) seek(exo, audioPos + seekLeadMs)
            return
        }
        val nudge = if (abs(drift) > IGNORE_DRIFT_MS) (-drift / 1000f).coerceIn(-0.1f, 0.1f) else 0f
        setSpeed(exo, speed * (1f + nudge))
    }

    private fun seek(exo: ExoPlayer, positionMs: Long) {
        lastSeekAt = System.currentTimeMillis()
        seekStartedAt = lastSeekAt
        exo.seekTo(positionMs.coerceAtLeast(0L))
    }

    private fun setSpeed(exo: ExoPlayer, speed: Float) {
        if (abs(exo.playbackParameters.speed - speed) > 0.005f) {
            exo.playbackParameters = PlaybackParameters(speed)
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\player\MusicVideoEngine.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\player\MusicVideoModels.kt =====
package com.deep.musicplayer.ui.player

import androidx.media3.common.MediaItem
import com.deep.musicplayer.YouTubeRepository
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

data class Song(
    val videoId: String,
    val title: String,
    val artist: String,
    val isVideo: Boolean = true
)

object MusicOnlyPlayback {
    fun showsPicture(videoId: String): Boolean = true
}

data class MusicVideoQualityUi(
    val held: Int? = null,
    val heights: List<Int> = emptyList(),
    val activeHeight: Int? = null
)

object InnerTubeXResolver {
    val sessionGeneration = MutableStateFlow(0)
    fun onVideoRefused() {}

    class VideoStream(
        val url: String,
        val aspect: Float = 16f/9f,
        val heights: List<Int> = listOf(720, 1080),
        val height: Int = 720,
        val profileId: String = "web",
        val headers: Map<String, String> = emptyMap()
    )

    suspend fun extractVideo(videoId: String, cap: Int, skip: Set<String>, ageRestricted: Boolean = false): VideoStream? =
        withContext(Dispatchers.IO) {
            YouTubeRepository.resolveVideoWithNewPipe(videoId, cap)?.let { return@withContext it }

            val resolved = InnerTubeEngine.resolveVideoStreamUrl(videoId, clientName = "TVHTML5_SIMPLY_EMBEDDED_PLAYER")
                ?: InnerTubeEngine.resolveVideoStreamUrl(videoId, clientName = "ANDROID")
                ?: InnerTubeEngine.resolveVideoStreamUrl(videoId, clientName = "WEB")
            if (resolved == null || resolved.url.isBlank()) return@withContext null
            VideoStream(
                url = resolved.url,
                aspect = 16f/9f,
                heights = listOf(360, 480, 720, 1080),
                height = 720,
                profileId = resolved.clientName,
                headers = resolved.headers
            )
        }
}

fun MediaItem.toSong(): Song {
    val id = mediaId.removePrefix("yt_").removePrefix("ytid://")
    val title = mediaMetadata.title?.toString().orEmpty()
    val artist = mediaMetadata.artist?.toString().orEmpty()
    return Song(videoId = id, title = title, artist = artist, isVideo = true)
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\player\MusicVideoModels.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\player\MusicVideoOverlay.kt =====
@file:OptIn(UnstableApi::class)

package com.deep.musicplayer.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.WindowManager
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.delay

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun MusicVideoOverlay(
    videoId: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val quality by MusicVideoEngine.quality.collectAsStateWithLifecycle()
    var qualityMenuExpanded by remember(videoId) { mutableStateOf(false) }
    var isFullScreen by remember(videoId) { mutableStateOf(false) }
    var controlsVisible by remember(videoId) { mutableStateOf(true) }

    fun setFullScreen(fullScreen: Boolean) {
        isFullScreen = fullScreen
        context.findActivity()?.requestedOrientation = if (fullScreen) {
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    DisposableEffect(context) {
        onDispose {
            context.findActivity()?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    BackHandler(enabled = isFullScreen) { setFullScreen(false) }

    LaunchedEffect(controlsVisible, qualityMenuExpanded) {
        if (controlsVisible && !qualityMenuExpanded) {
            delay(4_000)
            controlsVisible = false
        }
    }

    Box(modifier) {
        VideoTapArea(onTap = { controlsVisible = !controlsVisible })
        if (controlsVisible) {
            VideoControlBar(
                quality = quality,
                fullScreen = isFullScreen,
                expanded = qualityMenuExpanded,
                onExpandedChange = { qualityMenuExpanded = it },
                onToggleFullScreen = { setFullScreen(!isFullScreen) },
                modifier = Modifier.align(Alignment.TopEnd).zIndex(1f),
            )
        }
    }

    if (isFullScreen) {
        Dialog(
            onDismissRequest = { setFullScreen(false) },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
            DisposableEffect(dialogWindow) {
                dialogWindow?.let { window ->
                    window.setBackgroundDrawable(ColorDrawable(AndroidColor.BLACK))
                    window.setDimAmount(1f)
                    window.setLayout(
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.MATCH_PARENT,
                    )
                    window.attributes = window.attributes.apply {
                        gravity = Gravity.FILL
                        width = WindowManager.LayoutParams.MATCH_PARENT
                        height = WindowManager.LayoutParams.MATCH_PARENT
                    }
                    window.decorView.post {
                        window.setLayout(
                            WindowManager.LayoutParams.MATCH_PARENT,
                            WindowManager.LayoutParams.MATCH_PARENT,
                        )
                    }
                    WindowInsetsControllerCompat(window, window.decorView).apply {
                        systemBarsBehavior =
                            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        hide(WindowInsetsCompat.Type.systemBars())
                    }
                }
                onDispose { }
            }
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                AndroidMusicVideo(
                    videoId = videoId,
                    fit = false,
                    onRenderedChanged = {},
                    modifier = Modifier.fillMaxSize(),
                    priority = 10,
                )
                VideoTapArea(onTap = { controlsVisible = !controlsVisible })
                if (controlsVisible) {
                    VideoControlBar(
                        quality = quality,
                        fullScreen = true,
                        expanded = qualityMenuExpanded,
                        onExpandedChange = { qualityMenuExpanded = it },
                        onToggleFullScreen = { setFullScreen(false) },
                        modifier = Modifier.align(Alignment.TopEnd).zIndex(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoTapArea(onTap: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onTap,
            )
    )
}

@Composable
private fun VideoControlBar(
    quality: MusicVideoQualityUi,
    fullScreen: Boolean,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onToggleFullScreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val qualityLabel = when {
        quality.held == null -> "Auto" + (quality.activeHeight?.let { " (${it}p)" } ?: "")
        else -> "${quality.held}p"
    }

    Row(
        modifier = modifier.padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            Surface(
                onClick = { onExpandedChange(true) },
                shape = RoundedCornerShape(6.dp),
                color = Color.Black.copy(alpha = 0.65f),
            ) {
                Text(
                    text = qualityLabel,
                    color = Color.White,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                )
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { onExpandedChange(false) },
                modifier = Modifier.background(Color(0xFF1C1C1E)),
            ) {
                DropdownMenuItem(
                    text = { Text("Auto", color = if (quality.held == null) Color(0xFF1ED760) else Color.White) },
                    onClick = {
                        onExpandedChange(false)
                        MusicVideoEngine.setQuality(null)
                    },
                )
                quality.heights.distinct().sortedDescending().forEach { height ->
                    val label = when (height) {
                        2160 -> "4K (2160p)"
                        1440 -> "2K (1440p)"
                        1080 -> "FullHD (1080p)"
                        720 -> "HD (720p)"
                        else -> "${height}p"
                    }
                    DropdownMenuItem(
                        text = {
                            Text(
                                label,
                                color = if (quality.held == height) Color(0xFF1ED760) else Color.White,
                            )
                        },
                        onClick = {
                            onExpandedChange(false)
                            MusicVideoEngine.setQuality(height)
                        },
                    )
                }
            }
        }

        IconButton(
            onClick = onToggleFullScreen,
            modifier = Modifier
                .size(32.dp)
                .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(6.dp)),
        ) {
            Icon(
                imageVector = if (fullScreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                contentDescription = if (fullScreen) "Exit fullscreen" else "Fullscreen",
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\player\MusicVideoOverlay.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\player\NowPlaying.kt =====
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

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\player\NowPlaying.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\player\PlayerActionRow.kt =====
package com.deep.musicplayer.ui.player

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun PlayerActionRow(
    state: PlayerUiState,
    actions: PlayerActions,
    modifier: Modifier = Modifier
) {
    val isDark = true
    val iconColor = if (isDark) Color.White.copy(alpha = 0.85f) else Color(0xFF1C1C1E).copy(alpha = 0.85f)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 1. Lyrics
        IconButton(onClick = { actions.openLyrics() }) {
            Icon(
                imageVector = Icons.Default.Lyrics,
                contentDescription = "Lyrics",
                tint = iconColor,
                modifier = Modifier.size(24.dp)
            )
        }

        // 2. Download
        IconButton(onClick = { actions.download() }) {
            Icon(
                imageVector = if (state.isDownloaded) Icons.Default.DownloadDone else Icons.Default.Download,
                contentDescription = "Download",
                tint = if (state.isDownloaded) Color(0xFF4CAF50) else iconColor,
                modifier = Modifier.size(24.dp)
            )
        }

        // 3. Add to Playlist
        IconButton(onClick = { actions.addToPlaylist() }) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                contentDescription = "Add to Playlist",
                tint = iconColor,
                modifier = Modifier.size(24.dp)
            )
        }

        // 4. Like / Favorite
        IconButton(onClick = { actions.toggleLike() }) {
            Icon(
                imageVector = if (state.isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                contentDescription = "Like",
                tint = if (state.isLiked) Color(0xFFFA233B) else iconColor,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\player\PlayerActionRow.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\player\PlayerStyle.kt =====
package com.deep.musicplayer.ui.player

enum class PlayerStyle(val label: String, val description: String) {
    V8("Wavy Seek Hero", "Large focal wavy seekbar with ambient glow"),
    V9("Compact Foldable", "Optimized compact card layout for small/foldable screens"),
    V10("Adaptive Wide", "Side-by-side two pane landscape layout")
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\player\PlayerStyle.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\player\PlayerUiState.kt =====
package com.deep.musicplayer.ui.player

import com.deep.musicplayer.Track

data class PlayerUiState(
    val track: Track? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isLiked: Boolean = false,
    val isDownloaded: Boolean = false,
    val isShuffleOn: Boolean = false,
    val repeatMode: Int = 0,
    val canSkipPrevious: Boolean = true,
    val canSkipNext: Boolean = true
)

interface PlayerActions {
    fun playPause()
    fun next()
    fun prev()
    fun seek(ms: Long)
    fun toggleShuffle()
    fun cycleRepeat()
    fun toggleLike()
    fun download()
    fun addToPlaylist()
    fun openLyrics()
    fun openQueue()
    fun collapse()
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\player\PlayerUiState.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\player\PlayerViewModel.kt =====
package com.deep.musicplayer.ui.player

import android.app.Application
import android.content.ComponentName
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.deep.musicplayer.PlaybackService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi

data class PlayerState(
    val isPlaying: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val artworkUri: String = "",
    val duration: Long = 0L,
)

@OptIn(UnstableApi::class)
class PlayerViewModel(app: Application) : AndroidViewModel(app) {
    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    private val _position = MutableStateFlow(0L)
    val position: StateFlow<Long> = _position.asStateFlow()

    private var controller: MediaController? = null
    private var ticker: Job? = null

    init {
        try {
            val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
            val future = MediaController.Builder(app, token).buildAsync()
            future.addListener({
                try {
                    controller = future.get().also { c ->
                        c.addListener(object : Player.Listener {
                            override fun onIsPlayingChanged(isPlaying: Boolean) {
                                _state.update { it.copy(isPlaying = isPlaying) }
                                if (isPlaying) startTicker() else ticker?.cancel()
                            }
                            override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
                                syncMetadata(c)
                            }
                        })
                        syncMetadata(c)
                        if (c.isPlaying) startTicker()
                    }
                } catch (_: Exception) {
                }
            }, ContextCompat.getMainExecutor(app))
        } catch (_: Exception) {
        }
    }

    private fun syncMetadata(c: MediaController) {
        val m = c.mediaMetadata
        _state.update {
            it.copy(
                title = m.title?.toString().orEmpty(),
                artist = m.artist?.toString().orEmpty(),
                artworkUri = m.artworkUri?.toString().orEmpty(),
                duration = c.duration.coerceAtLeast(0L),
            )
        }
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = viewModelScope.launch {
            while (isActive) {
                _position.value = controller?.currentPosition ?: 0L
                delay(250)
            }
        }
    }

    fun togglePlay() {
        controller?.let { if (it.isPlaying) it.pause() else it.play() }
    }

    fun seekTo(ms: Long) {
        controller?.seekTo(ms)
    }

    override fun onCleared() {
        super.onCleared()
        ticker?.cancel()
        controller?.release()
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\player\PlayerViewModel.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\player\RadialSongCarousel.kt =====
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

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\player\RadialSongCarousel.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\player\styles\PlayerV10.kt =====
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
import androidx.compose.ui.draw.shadow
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
fun PlayerV10(
    state: PlayerUiState,
    actions: PlayerActions,
    modifier: Modifier = Modifier
) {
    val track = state.track

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = { actions.collapse() }) {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Collapse", tint = Color.White, modifier = Modifier.size(32.dp))
            }
            Text("Adaptive Wide Two-Pane", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            IconButton(onClick = { actions.openQueue() }) {
                Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = "Queue", tint = Color.White, modifier = Modifier.size(24.dp))
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Two-Pane Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Pane: Cover Artwork & Info
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(200.dp)
                        .shadow(16.dp, RoundedCornerShape(20.dp))
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { actions.openLyrics() }
                ) {
                    AsyncImage(
                        model = track?.thumbnailUrl,
                        contentDescription = track?.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = track?.title ?: "Not Playing",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track?.artist ?: "Unknown Artist",
                    fontSize = 14.sp,
                    color = Color.White.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(20.dp))

            // Right Pane: Seekbar & Transport Controls
            Column(
                modifier = Modifier
                    .weight(1.2f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                WavySeekBar(
                    positionMs = state.positionMs,
                    durationMs = state.durationMs,
                    isPlaying = state.isPlaying,
                    onSeek = { actions.seek(it) }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(formatTime(state.positionMs), fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
                    Text(formatTime(state.durationMs), fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
                }

                Spacer(modifier = Modifier.height(28.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { actions.toggleShuffle() }) {
                        Icon(Icons.Default.Shuffle, contentDescription = "Shuffle", tint = if (state.isShuffleOn) Color(0xFFFA233B) else Color.White.copy(alpha = 0.6f), modifier = Modifier.size(24.dp))
                    }
                    IconButton(onClick = { actions.prev() }) {
                        Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(36.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFA233B))
                            .clickable { actions.playPause() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = "Play/Pause", tint = Color.White, modifier = Modifier.size(36.dp))
                    }
                    IconButton(onClick = { actions.next() }) {
                        Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(36.dp))
                    }
                    IconButton(onClick = { actions.cycleRepeat() }) {
                        Icon(if (state.repeatMode == 2) Icons.Default.RepeatOne else Icons.Default.Repeat, contentDescription = "Repeat", tint = if (state.repeatMode > 0) Color(0xFFFA233B) else Color.White.copy(alpha = 0.6f), modifier = Modifier.size(24.dp))
                    }
                }
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val min = totalSec / 60
    val sec = totalSec % 60
    return String.format(Locale.getDefault(), "%d:%02d", min, sec)
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\player\styles\PlayerV10.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\player\styles\PlayerV8.kt =====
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
import androidx.compose.ui.draw.shadow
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
fun PlayerV8(
    state: PlayerUiState,
    actions: PlayerActions,
    modifier: Modifier = Modifier
) {
    val track = state.track

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = { actions.collapse() }) {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Collapse", tint = Color.White, modifier = Modifier.size(32.dp))
            }
            Text("Wavy Seek Hero", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            IconButton(onClick = { actions.openQueue() }) {
                Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = "Queue", tint = Color.White, modifier = Modifier.size(24.dp))
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Small Top Header Artwork
        Box(
            modifier = Modifier
                .size(160.dp)
                .shadow(12.dp, RoundedCornerShape(20.dp))
                .clip(RoundedCornerShape(20.dp))
                .clickable { actions.openLyrics() }
        ) {
            AsyncImage(
                model = track?.thumbnailUrl,
                contentDescription = track?.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = track?.title ?: "Not Playing",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = track?.artist ?: "Unknown Artist",
            fontSize = 15.sp,
            color = Color.White.copy(alpha = 0.7f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.weight(1f))

        // Large Wavy Seekbar Hero
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color.White.copy(alpha = 0.1f))
                .padding(20.dp)
        ) {
            WavySeekBar(
                positionMs = state.positionMs,
                durationMs = state.durationMs,
                isPlaying = state.isPlaying,
                onSeek = { actions.seek(it) }
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(formatTime(state.positionMs), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text(formatTime(state.durationMs), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { actions.toggleShuffle() }) {
                Icon(Icons.Default.Shuffle, contentDescription = "Shuffle", tint = if (state.isShuffleOn) Color(0xFFFA233B) else Color.White.copy(alpha = 0.6f), modifier = Modifier.size(24.dp))
            }
            IconButton(onClick = { actions.prev() }) {
                Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(36.dp))
            }
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFA233B))
                    .clickable { actions.playPause() },
                contentAlignment = Alignment.Center
            ) {
                Icon(if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = "Play/Pause", tint = Color.White, modifier = Modifier.size(36.dp))
            }
            IconButton(onClick = { actions.next() }) {
                Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(36.dp))
            }
            IconButton(onClick = { actions.cycleRepeat() }) {
                Icon(if (state.repeatMode == 2) Icons.Default.RepeatOne else Icons.Default.Repeat, contentDescription = "Repeat", tint = if (state.repeatMode > 0) Color(0xFFFA233B) else Color.White.copy(alpha = 0.6f), modifier = Modifier.size(24.dp))
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val min = totalSec / 60
    val sec = totalSec % 60
    return String.format(Locale.getDefault(), "%d:%02d", min, sec)
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\player\styles\PlayerV8.kt =====

