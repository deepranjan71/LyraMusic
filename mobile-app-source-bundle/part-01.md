# Lyra Music Android App - Complete Source Bundle

Generated from current mobile app sources. Each part ends only at a complete file boundary; use all parts in numerical order for the full bundle. API-key-shaped strings are redacted. Binary assets, generated dumps, TV module, and local signing configuration are excluded.

===== BEGIN FILE: app\build.gradle.kts =====
import com.android.build.gradle.internal.tasks.CheckAarMetadataTask
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        freeCompilerArgs.addAll(
            "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.media3.common.util.UnstableApi"
        )
    }
}

tasks.withType<CheckAarMetadataTask>().configureEach {
    enabled = false
}

android {
    namespace = "com.deep.musicplayer"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.deep.musicplayer"
        minSdk = 30
        targetSdk = 35
        versionCode = 2
        versionName = "2.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            storeFile = file("lyra-release-key.jks")
            storePassword = "lyra123456"
            keyAlias = "lyra"
            keyPassword = "lyra123456"
            enableV1Signing = true
            enableV2Signing = true
        }
        getByName("debug") {
            enableV1Signing = true
            enableV2Signing = true
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    // AndroidX Core & Activity
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("androidx.activity:activity-compose:1.9.1")

    // Jetpack Compose BOM
    val composeBom = platform("androidx.compose:compose-bom:2024.06.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")

    // Media3 (ExoPlayer + Session for background playback)
    val media3Version = "1.3.1"
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-exoplayer-dash:$media3Version")
    implementation("androidx.media3:media3-exoplayer-hls:$media3Version")
    implementation("androidx.media3:media3-session:$media3Version")
    implementation("androidx.media3:media3-common:$media3Version")
    implementation("androidx.media3:media3-ui:$media3Version")

    // Reorderable LazyColumn
    implementation("sh.calvin.reorderable:reorderable:3.0.0")

    // Coil (Album Art)
    implementation("io.coil-kt:coil-compose:2.6.0")

    // OkHttp (API queries & stream extraction)
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Jetpack Glance (Home Screen Widget)
    implementation("androidx.glance:glance-appwidget:1.2.0")
    implementation("androidx.glance:glance-material3:1.2.0")

    // MediaRouter (System Output Switcher)
    implementation("androidx.mediarouter:mediarouter:1.7.0")

    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // Testing & Debug
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.27.1")
    implementation("androidx.compose.material:material-icons-extended:1.7.5")
    implementation("androidx.palette:palette-ktx:1.0.0")
    implementation("com.google.code.gson:gson:2.10.1")
    implementation("com.google.ai.client.generativeai:generativeai:0.9.0")
    implementation("dev.chrisbanes.haze:haze:0.7.3")
    implementation("sh.calvin.reorderable:reorderable:3.1.0")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
}
===== END FILE: app\build.gradle.kts =====

===== BEGIN FILE: app\proguard-rules.pro =====
# Keep Gson reflection metadata and models
-keepclassmembers enum * { *; }
-keepattributes Signature, *Annotation*, InnerClasses, EnclosingMethod

# Keep model data classes from being obfuscated by R8 for Gson serialization
-keep class com.deep.musicplayer.Track { *; }
-keep class com.deep.musicplayer.Album { *; }
-keep class com.deep.musicplayer.Artist { *; }
-keep class com.deep.musicplayer.ArtistCatalog { *; }
-keep class com.deep.musicplayer.RichSearchResult { *; }
-keep class com.deep.musicplayer.Playlist { *; }
-keepclassmembers class com.deep.musicplayer.** {
    <fields>;
    <init>(...);
}

# Preserve Android Build properties & system telemetry against Xiaomi null property crashes
-keepclassmembers class android.os.Build { *; }
-keepclassmembers class android.os.Build$VERSION { *; }
-dontwarn android.os.Build**

# Keep Google Firestore & Protobuf Well-Known Types (LatLng, Date, Color, etc.)
-keep class com.google.type.LatLng { *; }
-keep class com.google.type.LatLngOrBuilder { *; }
-keep class com.google.type.** { *; }
-keep class com.google.firestore.v1.** { *; }
-keep class com.google.protobuf.** { *; }
-keep class com.google.firebase.firestore.** { *; }
-keep class com.google.firebase.** { *; }
-keep class org.schabi.newpipe.** { *; }
-keep class org.mozilla.javascript.** { *; }

-dontwarn com.google.type.**
-dontwarn com.google.protobuf.**
-dontwarn com.google.firebase.**
-dontwarn com.google.rpc.**
-dontwarn java.beans.**
-dontwarn javax.script.**
-dontwarn org.mozilla.javascript.**

# Strip debug and verbose Log calls in release builds
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static *** i(...);
}

===== END FILE: app\proguard-rules.pro =====

===== BEGIN FILE: app\src\androidTest\java\com\deep\musicplayer\ExampleInstrumentedTest.kt =====
package com.deep.musicplayer

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4

import org.junit.Test
import org.junit.runner.RunWith

import org.junit.Assert.*

/**
 * Instrumented test, which will execute on an Android device.
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
@RunWith(AndroidJUnit4::class)
class ExampleInstrumentedTest {
    @Test
    fun useAppContext() {
        // Context of the app under test.
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("com.deep.musicplayer", appContext.packageName)
    }
}
===== END FILE: app\src\androidTest\java\com\deep\musicplayer\ExampleInstrumentedTest.kt =====

===== BEGIN FILE: app\src\main\AndroidManifest.xml =====
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="com.deep.musicplayer">

    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
    <uses-permission android:name="android.permission.WAKE_LOCK" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK" />
    <uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE" android:maxSdkVersion="32" />
    <uses-permission android:name="android.permission.WRITE_EXTERNAL_STORAGE" android:maxSdkVersion="32" />
    <uses-permission android:name="android.permission.READ_MEDIA_AUDIO" />
    <uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_DATA_SYNC" />

    <uses-feature android:name="android.software.leanback" android:required="false" />
    <uses-feature android:name="android.hardware.touchscreen" android:required="false" />

    <application
        android:name=".MusicApp"
        android:allowBackup="false"
        android:icon="@mipmap/ic_launcher"
        android:label="@string/app_name"
        android:roundIcon="@mipmap/ic_launcher_round"
        android:banner="@mipmap/ic_launcher"
        android:supportsRtl="true"
        android:theme="@style/Theme.Music"
        android:usesCleartextTraffic="false">

        <meta-data
            android:name="com.google.android.gms.car.application"
            android:resource="@xml/automotive_app_desc" />

        <activity
            android:name="com.deep.musicplayer.MainActivity"
            android:exported="true"
            android:supportsPictureInPicture="true"
            android:configChanges="orientation|screenSize|screenLayout|smallestScreenSize|keyboardHidden">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
                <category android:name="android.intent.category.LEANBACK_LAUNCHER" />
            </intent-filter>
        </activity>

        <receiver
            android:name="com.deep.musicplayer.widget.LyraNowPlayingWidgetReceiver"
            android:exported="true">
            <intent-filter>
                <action android:name="android.appwidget.action.APPWIDGET_UPDATE" />
            </intent-filter>
            <meta-data
                android:name="android.appwidget.provider"
                android:resource="@xml/lyra_widget_info" />
        </receiver>

        <service
            android:name="com.deep.musicplayer.PlaybackService"
            android:foregroundServiceType="mediaPlayback"
            android:exported="true">
            <intent-filter>
                <action android:name="androidx.media3.session.MediaSessionService" />
                <action android:name="androidx.media3.session.MediaLibraryService" />
                <action android:name="android.media.browse.MediaBrowserService" />
            </intent-filter>
        </service>

        <service
            android:name="com.deep.musicplayer.playback.LyraDownloadService"
            android:foregroundServiceType="dataSync"
            android:exported="false">
            <intent-filter>
                <action android:name="androidx.media3.exoplayer.downloadService.action.RESTART" />
                <category android:name="android.intent.category.DEFAULT" />
            </intent-filter>
        </service>

    </application>
</manifest>

===== END FILE: app\src\main\AndroidManifest.xml =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\AIMoodRepository.kt =====
package com.deep.musicplayer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

data class MoodProfile(
    val id: String,
    val name: String,
    val icon: String,
    val primaryQuery: String,
    val secondaryQuery: String,
    val gradientColors: List<Long>
)

object AIMoodRepository {

    val defaultMoods = listOf(
        MoodProfile(
            id = "chill",
            name = "Bollywood Chill",
            icon = "🧘",
            primaryQuery = "Top Bollywood Acoustic Hits",
            secondaryQuery = "Arijit Singh Chill Melodies",
            gradientColors = listOf(0xFF00B4DB, 0xFF0083B0)
        ),
        MoodProfile(
            id = "workout",
            name = "Workout Energy",
            icon = "⚡",
            primaryQuery = "Punjabi Fire Gym Hits",
            secondaryQuery = "Global Top 50 EDM",
            gradientColors = listOf(0xFFF7971E, 0xFFFFD200)
        ),
        MoodProfile(
            id = "drive",
            name = "Late Night Drive",
            icon = "🌙",
            primaryQuery = "Bollywood Late Night Drive Hits",
            secondaryQuery = "The Weeknd Taylor Swift Hits",
            gradientColors = listOf(0xFF2C3E50, 0xFF4CA1AF)
        ),
        MoodProfile(
            id = "romance",
            name = "Bollywood Romance",
            icon = "🌧️",
            primaryQuery = "Top Bollywood Romantic Hits",
            secondaryQuery = "Arijit Singh Shreya Ghoshal Hits",
            gradientColors = listOf(0xFFEE9CA7, 0xFFFFDDE1)
        ),
        MoodProfile(
            id = "focus",
            name = "Focus Beats",
            icon = "🎯",
            primaryQuery = "AR Rahman Instrumental Hits",
            secondaryQuery = "LoFi Bollywood Focus",
            gradientColors = listOf(0xFF11998E, 0xFF38EF7D)
        ),
        MoodProfile(
            id = "sad",
            name = "Emotional Hits",
            icon = "💔",
            primaryQuery = "Top Bollywood Sad Melodies",
            secondaryQuery = "Arijit Singh B Praak Hits",
            gradientColors = listOf(0xFF833AB4, 0xFFFD1D1D)
        ),
        MoodProfile(
            id = "party",
            name = "Party Anthems",
            icon = "🎉",
            primaryQuery = "Top Bollywood Party Hits 2025",
            secondaryQuery = "Badshah Honey Singh Hits",
            gradientColors = listOf(0xFFDA22FF, 0xFF9733EE)
        )
    )

    suspend fun generateMoodPlaylist(mood: MoodProfile): Album = coroutineScope {
        val req1 = async(Dispatchers.IO) { MusicRepository.search(mood.primaryQuery) }
        val req2 = async(Dispatchers.IO) { MusicRepository.search(mood.secondaryQuery) }

        val tracks1 = req1.await()
        val tracks2 = req2.await()

        val combinedTracks = (tracks1 + tracks2).distinctBy { it.id }.shuffled()
        val topTracks = if (combinedTracks.isNotEmpty()) combinedTracks.take(20) else emptyList()

        val cover = topTracks.firstOrNull()?.thumbnailUrl.orEmpty()

        Album(
            id = "ai_mood_${mood.id}",
            title = "${mood.icon} ${mood.name}",
            artist = "Bollywood & Global Hits Mix",
            coverUrl = cover,
            year = "2025",
            tracks = topTracks
        )
    }

    suspend fun generateCustomPromptPlaylist(prompt: String): Album = withContext(Dispatchers.IO) {
        val tracks = MusicRepository.search("$prompt Bollywood Hits")
        val cover = tracks.firstOrNull()?.thumbnailUrl.orEmpty()

        Album(
            id = "ai_prompt_${prompt.hashCode()}",
            title = "🤖 AI: ${prompt.take(20)}",
            artist = "AI Prompt Mix",
            coverUrl = cover,
            year = "2025",
            tracks = tracks
        )
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\AIMoodRepository.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\AlbumCache.kt =====
package com.deep.musicplayer

import java.util.concurrent.ConcurrentHashMap

/**
 * In-memory track cache for Albums & Playlists.
 * Prevents re-fetching tracklists when the user re-opens an album or navigates back.
 */
object AlbumCache {
    private val cache = ConcurrentHashMap<String, List<Track>>()

    fun getTracks(albumId: String): List<Track>? {
        return cache[albumId]
    }

    fun putTracks(albumId: String, tracks: List<Track>) {
        if (albumId.isNotBlank() && tracks.isNotEmpty()) {
            cache[albumId] = tracks
        }
    }

    fun clear() {
        cache.clear()
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\AlbumCache.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\AlbumDetailBottomSheet.kt =====
package com.deep.musicplayer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumDetailBottomSheet(
    album: Album,
    tracks: List<Track>,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onTrackSelected: (List<Track>, Int) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
        ) {
            // Album Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = album.coverUrl,
                    contentDescription = album.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(80.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = album.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = album.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (isLoading) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Loading tracks...")
                }
            } else if (tracks.isEmpty()) {
                Text(
                    text = "No songs found for this album.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    itemsIndexed(tracks) { index, track ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onTrackSelected(tracks, index)
                                    onDismiss()
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${index + 1}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(28.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = track.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\AlbumDetailBottomSheet.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\AlbumDetailScreen.kt =====
package com.deep.musicplayer

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import android.widget.Toast
import com.deep.musicplayer.automix.AutomixEngine
import com.deep.musicplayer.automix.LyricLinkStore
import com.deep.musicplayer.automix.LyricMixBuilder
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import com.deep.musicplayer.ui.applemusic.AlbumScreen
import com.deep.musicplayer.ui.applemusic.AlbumUi
import com.deep.musicplayer.ui.applemusic.AppleTrack
import com.deep.musicplayer.ui.applemusic.BestPartMixRow
import com.deep.musicplayer.ui.applemusic.LyricMixRow
import com.deep.musicplayer.ui.applemusic.LyricMixState
import com.deep.musicplayer.automix.BestPartAutomixManager
import com.deep.musicplayer.data.spotify.SpotifyCanvasVault
import dev.chrisbanes.haze.HazeState

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AlbumDetailScreen(
    album: Album,
    onBack: () -> Unit,
    onTrackSelected: (List<Track>, Int) -> Unit,
    sharedScope: SharedTransitionScope? = null,
    animScope: AnimatedVisibilityScope? = null,
) {
    val context = LocalContext.current
    val artworkRepo = remember { ArtworkRepository.getInstance(context) }

    val cachedTracks = remember(album.id) { AlbumCache.getTracks(album.id) ?: album.tracks }
    var displayAlbum by remember(album.id) { mutableStateOf(album) }
    var albumTracks by remember(album.id) { mutableStateOf(cachedTracks) }
    var isTracksLoading by remember(album.id) { mutableStateOf(cachedTracks.isEmpty()) }

    val albumArtState by rememberAlbumArt(artworkRepo, displayAlbum.artist, displayAlbum.title, fallbackUrl = displayAlbum.coverUrl)
    val coverUrl = albumArtState?.url ?: displayAlbum.coverUrl

    val dominantColors = rememberDominantColors(
        context = context,
        artworkUri = coverUrl,
        defaultColors = DominantColors(primary = Color(0xFF1E293B), accent = Color(0xFF1ED760))
    )

    LaunchedEffect(album.id) {
        if (album.tracks.isNotEmpty()) {
            displayAlbum = album
            albumTracks = album.tracks
            AlbumCache.putTracks(album.id, album.tracks)
            isTracksLoading = false
        } else {
            val cached = AlbumCache.getTracks(album.id)
            if (!cached.isNullOrEmpty()) {
                albumTracks = cached
                isTracksLoading = false
            } else {
                isTracksLoading = true
                var tracks = if (album.id.startsWith("spotify_")) {
                    SpotifyRepository.getPlaylistTracks(album.id)
                } else {
                    val cleanId = album.id.removePrefix("yt_pl_").removePrefix("yt_")
                    coroutineScope {
                        val d1 = async(Dispatchers.IO) { InnerTubeEngine.getPlaylistTracks(cleanId) }
                        val d2 = async(Dispatchers.IO) { MusicRepository.getAlbumDetails(album.id) }
                        val d3 = async(Dispatchers.IO) { YouTubeRepository.getPlaylistTracks(cleanId) }
                        val t1 = d1.await()
                        if (t1.isNotEmpty()) t1 else {
                            val t2 = d2.await()
                            if (t2.isNotEmpty()) t2 else d3.await()
                        }
                    }
                }
                if (tracks.isNotEmpty()) {
                    albumTracks = tracks
                    AlbumCache.putTracks(album.id, tracks)
                }
                isTracksLoading = false
            }
        }
    }

    LaunchedEffect(albumTracks) {
        if (albumTracks.isNotEmpty()) {
            SpotifyCanvasVault.prefetchTracks(context, albumTracks)
        }
    }

    var mixState by remember(album.id) { mutableStateOf<LyricMixState>(LyricMixState.Idle) }
    var mixOrder by remember(album.id) { mutableStateOf<List<Track>?>(null) }
    var automixWasOn by remember(album.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    if (isTracksLoading) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            LyraWaveformLoading(maxHeight = 36.dp)
        }
    } else {
        val shownTracks = mixOrder ?: albumTracks
        val appleTracks = remember(shownTracks) {
            shownTracks.map { trk ->
                AppleTrack(
                    id = trk.id,
                    title = trk.title,
                    artist = trk.artist,
                    art = trk.thumbnailUrl,
                    explicit = false,
                    plays = null,
                    saved = LikedSongsManager.isLiked(trk)
                )
            }
        }

        val albumUi = AlbumUi(
            title = displayAlbum.title,
            artist = displayAlbum.artist,
            artistAvatar = coverUrl,
            meta = "${displayAlbum.year} • ${shownTracks.size} songs",
            art = coverUrl,
            seed = dominantColors.primary,
            tracks = appleTracks,
            footer = "℗ ${displayAlbum.year} Lyra Music Records"
        )

        val hazeState = remember { HazeState() }
        val inLibrary = LikedAlbumsManager.isLiked(displayAlbum)

        AlbumScreen(
            album = albumUi,
            inLibrary = inLibrary,
            nowPlayingId = QueueManager.currentTrack?.id,
            isPlaying = true,
            haze = hazeState,
            accent = dominantColors.accent,
            onBack = onBack,
            onPlayPause = {
                if (shownTracks.isNotEmpty()) onTrackSelected(shownTracks, 0)
            },
            onShuffle = {
                // shuffle breaks the word chain, so turn the mix off
                LyricLinkStore.clear(); mixOrder = null
                if (!automixWasOn) SettingsManager.isAutomixEnabled = false
                mixState = LyricMixState.Idle
                if (albumTracks.isNotEmpty()) onTrackSelected(albumTracks.shuffled(), 0)
            },
            onToggleLibrary = { LikedAlbumsManager.toggleLike(displayAlbum) },
            onTrackClick = { appleTrack ->
                val foundIndex = shownTracks.indexOfFirst { it.id == appleTrack.id }
                if (foundIndex != -1) onTrackSelected(shownTracks, foundIndex)
            },
            lyricMix = if (albumTracks.size >= 2) {
                {
                    val isBestPartActive = BestPartAutomixManager.isBestPartAutomixActive
                    BestPartMixRow(
                        isActive = isBestPartActive,
                        songCount = albumTracks.size,
                        onClick = {
                            if (isBestPartActive) {
                                BestPartAutomixManager.stopBestPartAutomix()
                            } else {
                                BestPartAutomixManager.startBestPartAutomix(shownTracks, 0, onTrackSelected)
                            }
                        }
                    )
                }
            } else null
        )
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\AlbumDetailScreen.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\AlbumQueue.kt =====
package com.deep.musicplayer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AlbumQueue(
    val albumTitle: String,
    val albumTracks: List<Track>,
    val startIndex: Int = 0,
    val artistName: String = ""
) : Queue {
    override val title: String = albumTitle
    override val preloadTrack: Track? = albumTracks.getOrNull(startIndex)

    override suspend fun getInitialStatus(): Queue.Status {
        return Queue.Status(
            title = albumTitle,
            tracks = albumTracks,
            startIndex = startIndex.coerceIn(0, (albumTracks.size - 1).coerceAtLeast(0))
        )
    }

    override fun hasNextPage(): Boolean = true

    override suspend fun nextPage(): List<Track> = withContext(Dispatchers.IO) {
        val artist = artistName.ifBlank { albumTracks.firstOrNull()?.artist.orEmpty() }
        if (artist.isNotBlank()) {
            RecommendationEngine.generateArtistRadio(artist)
        } else {
            emptyList()
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\AlbumQueue.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\AndroidAuto.kt =====
package com.deep.musicplayer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.core.graphics.PathParser
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaLibraryService.LibraryParams
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap

/**
 * Android Auto (and any other MediaBrowser client: Google Assistant, Wear OS, Bluetooth
 * head units) sees the app through this class.
 *
 * It only builds the browse tree and resolves "play this" requests into a queue; the
 * actual playback is still done by [PlaybackService] / [QueueManager].
 *
 * Browse tree (Android Auto shows at most 4 root items, as bottom tabs)
 *   lyra:root
 *   ├─ For You              lyra:foryou     personalised mix, cached
 *   ├─ Recent               lyra:recent
 *   ├─ Liked                lyra:liked
 *   └─ Library              lyra:library
 *        ├─ Playlists       lyra:playlists  ->  lyra:playlist:<id>   (grid with covers)
 *        └─ Downloads       lyra:downloads
 *
 * Playable ids look like  lyra:track/<encoded context>/<encoded track id>.
 * Android Auto only sends a single media id when the user taps a song, so the
 * context (which list the song was in) is encoded in the id. That lets us rebuild
 * the whole list as the queue, so "next" continues through the list.
 *
 * All functions are meant to be called on the main thread (the managers expose Compose
 * state); only [search] hops to IO.
 */
@UnstableApi
object AndroidAutoLibrary {
    private const val TAG = "AndroidAuto"

    const val ROOT = "lyra:root"
    const val FOR_YOU = "lyra:foryou"
    const val LIBRARY = "lyra:library"
    const val RECENT_ROOT = "lyra:recent_root"
    const val RECENT = "lyra:recent"
    const val LIKED = "lyra:liked"
    const val DOWNLOADS = "lyra:downloads"
    const val PLAYLISTS = "lyra:playlists"
    const val EQUALIZER = "lyra:equalizer"
    const val EQ_TOGGLE = "lyra:eq_toggle"
    private const val EQ_PRESET_PREFIX = "lyra:eq_preset:"
    const val QUEUE = "lyra:queue"
    const val SEARCH = "lyra:search"
    private const val PLAYLIST_PREFIX = "lyra:playlist:"
    private const val TRACK_PREFIX = "lyra:track/"

    /** Android Auto shows long lists poorly; it also limits what can be sent over binder. */
    private const val MAX_BROWSE_ITEMS = 100
    private const val MAX_SEARCH_RESULTS = 25

    // Content style hints understood by Android Auto (documented MediaBrowser extras).
    private const val KEY_SEARCH_SUPPORTED = "android.media.browse.SEARCH_SUPPORTED"
    private const val KEY_STYLE_BROWSABLE = "android.media.browse.CONTENT_STYLE_BROWSABLE_HINT"
    private const val KEY_STYLE_PLAYABLE = "android.media.browse.CONTENT_STYLE_PLAYABLE_HINT"
    private const val STYLE_LIST = 1
    private const val STYLE_GRID = 2
    private const val STYLE_CATEGORY_LIST = 3

    private const val FOR_YOU_TTL_MS = 15 * 60 * 1000L
    private const val FOR_YOU_TIMEOUT_MS = 4_000L

    data class PlayRequest(val queue: List<Track>, val startIndex: Int, val title: String?)

    @Volatile private var forYouTracks: List<Track> = emptyList()
    @Volatile private var forYouLoadedAt = 0L

    @Volatile private var lastSearchQuery: String = ""
    @Volatile private var lastSearchResults: List<Track> = emptyList()

    // ---------------------------------------------------------------- roots

    fun rootParams(): LibraryParams = LibraryParams.Builder()
        .setExtras(Bundle().apply {
            putBoolean(KEY_SEARCH_SUPPORTED, true)
            putInt(KEY_STYLE_BROWSABLE, STYLE_LIST)
            putInt(KEY_STYLE_PLAYABLE, STYLE_LIST)
        })
        .build()

    fun rootItem(): MediaItem = folder(ROOT, "Lyra")

    /** Returned when the system asks for the "recent" root (resume where you left off). */
    fun recentRootItem(): MediaItem = folder(RECENT_ROOT, "Recent")

    // ------------------------------------------------------------- browsing

    /** Children of [parentId], or null if the id is unknown. Not paginated. */
    suspend fun children(parentId: String): List<MediaItem>? = when {
        parentId == ROOT -> rootChildren()
        parentId == LIBRARY -> libraryChildren()
        parentId == FOR_YOU -> loadForYou().take(MAX_BROWSE_ITEMS).map { trackItem(FOR_YOU, it) }
        parentId == RECENT_ROOT -> {
            val last = RecentlyPlayedManager.recentlyPlayedTracks.firstOrNull()
                ?: QueueManager.currentTrack
            listOfNotNull(last).map { trackItem(RECENT, it) }
        }
        parentId == PLAYLISTS -> PlaylistManager.playlists.value
            .filter { it.id.isNotBlank() && it.tracks.isNotEmpty() }
            .map { playlist ->
                folder(
                    id = PLAYLIST_PREFIX + playlist.id,
                    title = playlist.title.ifBlank { "Playlist" },
                    subtitle = countLabel(playlist.tracks.size),
                    type = MediaMetadata.MEDIA_TYPE_PLAYLIST,
                    artwork = playlist.coverUrl.ifBlank { playlist.tracks.firstOrNull()?.thumbnailUrl },
                    icon = AutoIcons.Kind.PLAYLIST,
                    iconIsTile = true
                )
            }
        parentId == EQUALIZER -> equalizerChildren()
        isTrackFolder(parentId) -> tracksFor(parentId).take(MAX_BROWSE_ITEMS).map { trackItem(parentId, it) }
        else -> null
    }

    /** Single item lookup (Android Auto uses it to refresh now-playing / deep links). */
    fun item(mediaId: String): MediaItem? {
        parseTrackId(mediaId)?.let { (ctx, trackId) ->
            tracksFor(ctx).firstOrNull { it.id == trackId }?.let { return trackItem(ctx, it) }
        }
        when (mediaId) {
            ROOT -> return rootItem()
            RECENT_ROOT -> return recentRootItem()
        }
        if (mediaId == PLAYLISTS || mediaId == LIBRARY || isTrackFolder(mediaId)) {
            return (rootChildren() + libraryChildren()).firstOrNull { it.mediaId == mediaId }
                ?: folder(mediaId, titleFor(mediaId) ?: "Lyra")
        }
        // Raw track id (what the player reports as the current media id).
        QueueManager.currentQueue.firstOrNull { it.id == mediaId }?.let { return trackItem(QUEUE, it) }
        return null
    }

    fun searchResultItems(): List<MediaItem> =
        lastSearchResults.map { trackItem(SEARCH, it) }

    // --------------------------------------------------------------- search

    /** Searches and remembers the result so [searchResultItems] and play-by-id can use it. */
    suspend fun search(query: String): List<Track> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        if (q.equals(lastSearchQuery, ignoreCase = true) && lastSearchResults.isNotEmpty()) {
            return lastSearchResults
        }
        val results = withContext(Dispatchers.IO) {
            try {
                MusicRepository.search(q).ifEmpty { YouTubeRepository.search(q) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Search failed for '$q': ${e.message}")
                emptyList()
            }
        }.distinctBy { it.id }.take(MAX_SEARCH_RESULTS)
        lastSearchQuery = q
        lastSearchResults = results
        return results
    }

    // ----------------------------------------------------- play requests

    /** True if [item] is something this library should resolve (vs. a plain in-app item). */
    fun isLibraryRequest(item: MediaItem): Boolean =
        item.mediaId.startsWith("lyra:") ||
            (item.mediaId.isEmpty() && item.requestMetadata.searchQuery != null)

    /**
     * Turns a tapped item or a voice command into a queue.
     *  - tapped song          -> its whole list, starting at that song
     *  - tapped folder/play   -> the folder from the top
     *  - "play <something>"   -> search results
     *  - "play music" (blank) -> recent, then liked songs
     */
    suspend fun resolvePlay(item: MediaItem): PlayRequest? {
        val id = item.mediaId

        parseTrackId(id)?.let { (ctx, trackId) ->
            if (ctx == FOR_YOU) loadForYou()
            val list = tracksFor(ctx)
            val index = list.indexOfFirst { it.id == trackId }
            if (index >= 0) return PlayRequest(list, index, titleFor(ctx))
        }

        if (id == EQ_TOGGLE) {
            if (EqualizerManager.isEnabled) {
                EqualizerManager.isEnabled = false
            } else {
                EqualizerManager.isEnabled = true
                EqualizerManager.applyPreset(EqualizerManager.selectedPreset)
            }
            PlaybackService.updateCustomLayoutFromService()
            return null
        }

        if (id.startsWith(EQ_PRESET_PREFIX)) {
            val preset = id.removePrefix(EQ_PRESET_PREFIX)
            EqualizerManager.isEnabled = true
            EqualizerManager.applyPreset(preset)
            PlaybackService.updateCustomLayoutFromService()
            return null
        }

        if (id == RECENT_ROOT) return fromFolder(RECENT)
        if (id == PLAYLISTS || id == LIBRARY || id == EQUALIZER) return null
        if (id == FOR_YOU) loadForYou()
        if (isTrackFolder(id)) return fromFolder(id)

        val query = item.requestMetadata.searchQuery
        if (id.isEmpty() && query != null) {
            if (query.isNotBlank()) {
                val results = search(query)
                if (results.isNotEmpty()) return PlayRequest(results, 0, "Search: ${query.trim()}")
            }
            return fromFolder(RECENT) ?: fromFolder(LIKED)
        }
        return null
    }

    private fun fromFolder(ctx: String): PlayRequest? {
        val list = tracksFor(ctx)
        return if (list.isEmpty()) null else PlayRequest(list, 0, titleFor(ctx))
    }

    // -------------------------------------------------------------- helpers

    /** One page of [items]; a non-positive [pageSize] (or Int.MAX_VALUE) means "everything". */
    fun <T> paginate(items: List<T>, page: Int, pageSize: Int): List<T> {
        if (pageSize <= 0 || pageSize == Int.MAX_VALUE) return items
        val from = (page.toLong().coerceAtLeast(0L) * pageSize).coerceAtMost(items.size.toLong()).toInt()
        val to = (from.toLong() + pageSize).coerceAtMost(items.size.toLong()).toInt()
        return items.subList(from, to)
    }

    /** Four items = four bottom tabs in Android Auto, each with its own glyph. */
    private fun rootChildren(): List<MediaItem> = listOf(
        folder(FOR_YOU, "For You", icon = AutoIcons.Kind.FOR_YOU),
        folder(RECENT, "Recent", icon = AutoIcons.Kind.RECENT),
        folder(LIKED, "Liked", icon = AutoIcons.Kind.LIKED),
        folder(
            LIBRARY, "Library",
            icon = AutoIcons.Kind.LIBRARY,
            childBrowsableStyle = STYLE_CATEGORY_LIST
        )
    )

    private fun libraryChildren(): List<MediaItem> = listOf(
        folder(
            PLAYLISTS, "Playlists",
            subtitle = "${PlaylistManager.playlists.value.size} playlists",
            type = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS,
            icon = AutoIcons.Kind.PLAYLIST,
            iconIsTile = true,
            childBrowsableStyle = STYLE_GRID
        ),
        folder(
            DOWNLOADS, "Downloads",
            subtitle = countLabel(DownloadedSongsManager.downloadedTracks.value.size),
            icon = AutoIcons.Kind.DOWNLOADS,
            iconIsTile = true
        ),
        folder(
            EQUALIZER, "Equalizer & Sound Effects",
            subtitle = if (EqualizerManager.isEnabled) "On: ${EqualizerManager.selectedPreset}" else "Off",
            icon = AutoIcons.Kind.LIBRARY
        )
    )

    private fun equalizerChildren(): List<MediaItem> = listOf(
        folder(
            id = EQ_TOGGLE,
            title = if (EqualizerManager.isEnabled) "Status: Equalizer ON" else "Status: Equalizer OFF",
            subtitle = if (EqualizerManager.isEnabled) "Current Preset: ${EqualizerManager.selectedPreset} · Tap to Disable" else "Tap to Enable",
            icon = AutoIcons.Kind.LIBRARY
        )
    ) + listOf(
        "Flat / Reference",
        "Bass Boost",
        "Electronic / EDM",
        "Hip-Hop / Rap",
        "Rock / Metal",
        "Pop / Commercial",
        "Classical / Acoustic",
        "Vocal / Podcast",
        "Lo-Fi Chill",
        "Jazz Night"
    ).map { preset ->
        val active = EqualizerManager.isEnabled && EqualizerManager.selectedPreset == preset
        folder(
            id = EQ_PRESET_PREFIX + preset,
            title = if (active) "✓ $preset" else preset,
            subtitle = if (active) "Active EQ Preset" else "Tap to apply preset",
            icon = AutoIcons.Kind.LIBRARY
        )
    }

    /**
     * Personalised mix. Cached for 15 minutes and capped by a timeout so the tab never hangs
     * on a slow mobile connection; falls back to recent + liked songs.
     */
    private suspend fun loadForYou(): List<Track> {
        val fresh = forYouTracks.isNotEmpty() &&
            SystemClock.elapsedRealtime() - forYouLoadedAt < FOR_YOU_TTL_MS
        if (fresh) return forYouTracks

        val loaded = try {
            withTimeoutOrNull(FOR_YOU_TIMEOUT_MS) {
                withContext(Dispatchers.IO) { RecommendationEngine.getPersonalizedSuggestions() }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "For You failed: ${e.message}")
            null
        }.orEmpty().distinctBy { it.id }.take(50)

        if (loaded.isNotEmpty()) {
            forYouTracks = loaded
            forYouLoadedAt = SystemClock.elapsedRealtime()
            return loaded
        }
        val fallback = (RecentlyPlayedManager.recentlyPlayedTracks.toList() +
            LikedSongsManager.likedTracks.value.shuffled()).distinctBy { it.id }.take(30)
        if (fallback.isNotEmpty()) forYouTracks = fallback // not timestamped: retried next time
        return forYouTracks
    }

    private fun isTrackFolder(id: String): Boolean =
        id == FOR_YOU || id == RECENT || id == LIKED || id == DOWNLOADS || id == QUEUE ||
            id == SEARCH || id.startsWith(PLAYLIST_PREFIX)

    private fun tracksFor(ctx: String): List<Track> = when {
        ctx == FOR_YOU -> forYouTracks
        ctx == RECENT -> RecentlyPlayedManager.recentlyPlayedTracks.toList()
        ctx == LIKED -> LikedSongsManager.likedTracks.value
        ctx == DOWNLOADS -> DownloadedSongsManager.downloadedTracks.value
        ctx == QUEUE -> QueueManager.currentQueue
        ctx == SEARCH -> lastSearchResults
        ctx.startsWith(PLAYLIST_PREFIX) -> {
            val playlistId = ctx.removePrefix(PLAYLIST_PREFIX)
            PlaylistManager.playlists.value.firstOrNull { it.id == playlistId }?.tracks.orEmpty()
        }
        else -> emptyList()
    }

    private fun titleFor(ctx: String): String? = when {
        ctx == FOR_YOU -> "For You"
        ctx == RECENT -> "Recently Played"
        ctx == LIKED -> "Liked Songs"
        ctx == DOWNLOADS -> "Downloads"
        ctx == QUEUE -> "Up Next"
        ctx == PLAYLISTS -> "Playlists"
        ctx == SEARCH -> "Search"
        ctx.startsWith(PLAYLIST_PREFIX) -> {
            val playlistId = ctx.removePrefix(PLAYLIST_PREFIX)
            PlaylistManager.playlists.value.firstOrNull { it.id == playlistId }?.title
        }
        else -> null
    }

    private fun countLabel(count: Int) = if (count == 1) "1 song" else "$count songs"

    private fun playableId(ctx: String, trackId: String) =
        TRACK_PREFIX + Uri.encode(ctx) + "/" + Uri.encode(trackId)

    /** (context, trackId) for a playable id, or null if [mediaId] is not one. */
    private fun parseTrackId(mediaId: String): Pair<String, String>? {
        if (!mediaId.startsWith(TRACK_PREFIX)) return null
        val parts = mediaId.removePrefix(TRACK_PREFIX).split('/', limit = 2)
        if (parts.size != 2) return null
        return Uri.decode(parts[0]) to Uri.decode(parts[1])
    }

    private fun trackItem(ctx: String, track: Track): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setArtworkUri(browseArt(track.thumbnailUrl).takeIf { it.isNotBlank() }?.let(Uri::parse))
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .setExtras(Bundle().apply {
                if (track.durationMs > 0L) putLong("durationMs", track.durationMs)
            })
        return MediaItem.Builder()
            .setMediaId(playableId(ctx, track.id))
            .setMediaMetadata(metadata.build())
            .build()
    }

    private fun folder(
        id: String,
        title: String,
        subtitle: String? = null,
        type: Int = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
        artwork: String? = null,
        icon: AutoIcons.Kind? = null,
        iconIsTile: Boolean = false,
        childBrowsableStyle: Int = STYLE_LIST,
        childPlayableStyle: Int = STYLE_LIST
    ): MediaItem {
        val extras = Bundle().apply {
            putInt(KEY_STYLE_BROWSABLE, childBrowsableStyle)
            putInt(KEY_STYLE_PLAYABLE, childPlayableStyle)
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setMediaType(type)
            .setExtras(extras)
        val cover = artwork?.let(::browseArt)?.takeIf { it.isNotBlank() }
        if (cover != null) {
            metadata.setArtworkUri(Uri.parse(cover))
        } else if (icon != null) {
            AutoIcons.png(icon, iconIsTile)?.let {
                metadata.setArtworkData(it, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
            }
        }
        return MediaItem.Builder().setMediaId(id).setMediaMetadata(metadata.build()).build()
    }

    /**
     * Car screens show covers at roughly 150-250 px. Asking the CDN for that size instead of
     * the 500 px+ thumbnails the app stores makes lists load and scroll noticeably faster.
     */
    private fun browseArt(url: String): String {
        if (url.isBlank()) return url
        return url
            .replace(Regex("=w\\d+-h\\d+"), "=w256-h256")
            .replace("sddefault.jpg", "hqdefault.jpg")
    }
}

/**
 * Tab / folder icons drawn at runtime (Material glyph paths), so no image resources are needed.
 * Tabs get a plain white glyph (the car tints it); nested folders get a coloured tile.
 */
private object AutoIcons {
    enum class Kind(val path: String, val top: Int, val bottom: Int) {
        FOR_YOU(
            "M12,17.27L18.18,21l-1.64,-7.03L22,9.24l-7.19,-0.61L12,2 9.19,8.63 2,9.24l5.46,4.73L5.82,21z",
            0xFFFF6A88.toInt(), 0xFFFF3B5C.toInt()
        ),
        RECENT(
            "M13,3c-4.97,0 -9,4.03 -9,9L1,12l3.89,3.89 0.07,0.14L9,12L6,12c0,-3.87 3.13,-7 7,-7s7,3.13 7,7 -3.13,7 -7,7c-1.93,0 -3.68,-0.79 -4.94,-2.06l-1.42,1.42C8.27,19.99 10.51,21 13,21c4.97,0 9,-4.03 9,-9s-4.03,-9 -9,-9zM12,8v5l4.28,2.54 0.72,-1.21 -3.5,-2.08L13.5,8L12,8z",
            0xFF5B8CFF.toInt(), 0xFF3C5BFF.toInt()
        ),
        LIKED(
            "M12,21.35l-1.45,-1.32C5.4,15.36 2,12.28 2,8.5 2,5.42 4.42,3 7.5,3c1.74,0 3.41,0.81 4.5,2.09C13.09,3.81 14.76,3 16.5,3 19.58,3 22,5.42 22,8.5c0,3.78 -3.4,6.86 -8.55,11.54L12,21.35z",
            0xFFFF5E7E.toInt(), 0xFFE0245E.toInt()
        ),
        LIBRARY(
            "M20,2L8,2c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2L22,4c0,-1.1 -0.9,-2 -2,-2zM18,7h-3v5.5c0,1.38 -1.12,2.5 -2.5,2.5S10,13.88 10,12.5s1.12,-2.5 2.5,-2.5c0.57,0 1.08,0.19 1.5,0.51L14,5h4v2zM4,6L2,6v14c0,1.1 0.9,2 2,2h14v-2L4,20L4,6z",
            0xFF9B6BFF.toInt(), 0xFF6C3CFF.toInt()
        ),
        PLAYLIST(
            "M15,6H3v2h12V6zM15,10H3v2h12v-2zM3,16h8v-2H3v2zM17,6v8.18c-0.31,-0.11 -0.65,-0.18 -1,-0.18 -1.66,0 -3,1.34 -3,3s1.34,3 3,3 3,-1.34 3,-3V8h3V6h-5z",
            0xFF9B6BFF.toInt(), 0xFF6C3CFF.toInt()
        ),
        DOWNLOADS(
            "M19,9h-4V3H9v6H5l7,7 7,-7zM5,18v2h14v-2H5z",
            0xFF34D399.toInt(), 0xFF059669.toInt()
        )
    }

    private val cache = ConcurrentHashMap<String, ByteArray>()

    fun png(kind: Kind, tile: Boolean): ByteArray? {
        val key = "${kind.name}/$tile"
        cache[key]?.let { return it }
        return try {
            render(kind, tile).also { cache[key] = it }
        } catch (e: Exception) {
            Log.w("AndroidAuto", "Icon render failed for $key: ${e.message}")
            null
        }
    }

    private fun render(kind: Kind, tile: Boolean): ByteArray {
        val size = 256
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        if (tile) {
            paint.shader = LinearGradient(
                0f, 0f, size.toFloat(), size.toFloat(), kind.top, kind.bottom, Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), 56f, 56f, paint)
            paint.shader = null
        }

        val glyph = if (tile) 136f else 208f
        val path = PathParser.createPathFromPathData(kind.path)
        val matrix = Matrix().apply {
            setScale(glyph / 24f, glyph / 24f)
            postTranslate((size - glyph) / 2f, (size - glyph) / 2f)
        }
        path.transform(matrix)
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        canvas.drawPath(path, paint)

        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        bitmap.recycle()
        return out.toByteArray()
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\AndroidAuto.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\AppleMusicSlider.kt =====
package com.deep.musicplayer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deep.musicplayer.ui.theme.Motion
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Apple Music iOS Capsule Slider - Used for both Progress Scrubber and System Volume
 * Features bouncy expansion physics, drag haptics, rounded capsule track, and floating glass time bubble tooltip.
 */
@Composable
fun AppleMusicSlider(
    currentValue: Float,
    totalValue: Float,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = true,
    isWavy: Boolean = false,
    activeColor: Color = Color.White,
    inactiveColor: Color = Color.White.copy(alpha = 0.22f)
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    var isDragging by remember { mutableStateOf(false) }
    var isPressed by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var containerWidthPx by remember { mutableFloatStateOf(1f) }
    var lastHapticTime by remember { mutableLongStateOf(0L) }

    val waveTransition = rememberInfiniteTransition(label = "waveTransition")
    val wavePhase by waveTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )

    val touched = isDragging || isPressed
    val trackHeightDp = animateFloatAsState(
        targetValue = if (touched) 9f else 5.5f,
        animationSpec = Motion.bouncy(),
        label = "seekTrackHeight"
    )
    val thumbRadiusDp = animateFloatAsState(
        targetValue = if (touched) 10f else 6f,
        animationSpec = Motion.bouncy(),
        label = "seekThumbRadius"
    )

    val safeTotal = totalValue.coerceAtLeast(1f)
    val progressFraction = (dragFraction ?: (currentValue / safeTotal)).coerceIn(0f, 1f)

    val currentMs = (progressFraction * safeTotal).toLong()
    val elapsedText = remember(currentMs) {
        val totalSec = (currentMs / 1000).coerceAtLeast(0)
        val m = totalSec / 60
        val s = totalSec % 60
        String.format(Locale.US, "%02d:%02d", m, s)
    }

    val showTimeTooltip = touched && safeTotal > 30f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(safeTotal) {
                detectTapGestures(
                    onPress = { offset ->
                        containerWidthPx = size.width.toFloat().coerceAtLeast(1f)
                        isPressed = true
                        dragFraction = (offset.x / containerWidthPx).coerceIn(0f, 1f)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val released = tryAwaitRelease()
                        isPressed = false
                        if (released && !isDragging) {
                            dragFraction?.let { onSeek(it * safeTotal) }
                            dragFraction = null
                        }
                    },
                    onTap = { offset ->
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        onSeek((offset.x / width).coerceIn(0f, 1f) * safeTotal)
                    }
                )
            }
            .pointerInput(safeTotal) {
                detectDragGestures(
                    onDragStart = { offset ->
                        containerWidthPx = size.width.toFloat().coerceAtLeast(1f)
                        isDragging = true
                        dragFraction = (offset.x / containerWidthPx).coerceIn(0f, 1f)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val newFraction = (change.position.x / containerWidthPx).coerceIn(0f, 1f)
                        if (dragFraction != newFraction) {
                            dragFraction = newFraction
                            onSeek(newFraction * safeTotal)
                            val now = System.currentTimeMillis()
                            if (now - lastHapticTime > 40L) {
                                lastHapticTime = now
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                    },
                    onDragEnd = {
                        dragFraction?.let { onSeek(it * safeTotal) }
                        dragFraction = null
                        isDragging = false
                    },
                    onDragCancel = {
                        dragFraction = null
                        isDragging = false
                    }
                )
            }
    ) {
        // Floating Glass Time Tooltip Bubble while dragging progress
        AnimatedVisibility(
            visible = showTimeTooltip,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier.align(Alignment.TopStart)
        ) {
            val thumbXOffsetDp = with(density) { (containerWidthPx * progressFraction - 28.dp.toPx()).coerceAtLeast(0f).toDp() }
            Box(
                modifier = Modifier
                    .offset { IntOffset(with(density) { thumbXOffsetDp.toPx() }.roundToInt(), -38.dp.roundToPx()) }
                    .shadow(8.dp, RoundedCornerShape(12.dp))
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF1E1E22))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = elapsedText,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Canvas(modifier = Modifier.matchParentSize()) {
            containerWidthPx = size.width
            val canvasWidth = size.width
            val centerY = size.height / 2f
            val trackHeight = trackHeightDp.value.dp.toPx()
            val thumbRadius = thumbRadiusDp.value.dp.toPx()

            val activeWidth = (canvasWidth * progressFraction).coerceIn(0f, canvasWidth)

            // 1. Inactive Track Line
            drawLine(
                color = inactiveColor,
                start = Offset(0f, centerY),
                end = Offset(canvasWidth, centerY),
                strokeWidth = trackHeight,
                cap = StrokeCap.Round
            )

            // 2. Active Track Line (Straight or Wavy)
            if (activeWidth > 0f) {
                if (isWavy && isPlaying) {
                    val waveLength = 24.dp.toPx()
                    val waveAmplitude = 3.5f.dp.toPx()
                    val phase = wavePhase
                    val wavePath = Path().apply {
                        moveTo(0f, centerY)
                        var x = 0f
                        val halfWavelength = waveLength / 2f
                        while (x < activeWidth) {
                            val nextX = (x + halfWavelength).coerceAtMost(activeWidth)
                            val controlX = x + (nextX - x) / 2f
                            val currentAmp = sin((x / waveLength) * 2 * Math.PI + phase).toFloat() * waveAmplitude
                            val controlY = centerY + currentAmp
                            quadraticTo(controlX, controlY, nextX, centerY)
                            x = nextX
                        }
                    }

                    drawPath(
                        path = wavePath,
                        color = activeColor,
                        style = Stroke(width = trackHeight, cap = StrokeCap.Round)
                    )
                } else {
                    drawLine(
                        color = activeColor,
                        start = Offset(0f, centerY),
                        end = Offset(activeWidth, centerY),
                        strokeWidth = trackHeight,
                        cap = StrokeCap.Round
                    )
                }

                // 3. Thumb Handle
                drawCircle(
                    color = activeColor,
                    radius = thumbRadius,
                    center = Offset(activeWidth, centerY)
                )
            }
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\AppleMusicSlider.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\AppUpdateDialog.kt =====
package com.deep.musicplayer

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.deep.musicplayer.ui.applemusic.GlassCard
import com.deep.musicplayer.ui.applemusic.GlassDialogSurface
import com.deep.musicplayer.ui.applemusic.GlassTier
import com.deep.musicplayer.ui.applemusic.LocalAppGlassAccent
import com.deep.musicplayer.ui.applemusic.appGlass
import kotlinx.coroutines.launch

@Composable
fun AppUpdateDialog(
    updateInfo: AppUpdateInfo,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accent = LocalAppGlassAccent.current
    val readyGreen = Color(0xFF1ED760)

    var isDownloading by remember { mutableStateOf(false) }
    var isDownloaded by remember {
        mutableStateOf(AppUpdateManager.isApkDownloaded(context, updateInfo.latestVersionName))
    }
    var downloadProgress by remember { mutableFloatStateOf(0f) }

    Dialog(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !isDownloading,
            dismissOnClickOutside = !isDownloading
        )
    ) {
        GlassDialogSurface(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .padding(vertical = 24.dp)
        ) {
            // Centered Header
            Text(
                text = "Software Update",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 22.sp,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(4.dp))

            val safeProgress = downloadProgress.coerceIn(0f, 1f)
            Text(
                text = when {
                    isDownloaded -> "Ready to install ${updateInfo.latestVersionName}"
                    isDownloading -> "Downloading Lyra ${updateInfo.latestVersionName} (${(safeProgress * 100).toInt()}%)..."
                    else -> "Version ${updateInfo.latestVersionName} is available"
                },
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = if (isDownloaded) readyGreen else Color.White.copy(alpha = 0.68f),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(14.dp))

            if (isDownloading || isDownloaded) {
                LinearProgressIndicator(
                    progress = { if (isDownloaded) 1f else safeProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape),
                    color = readyGreen,
                    trackColor = Color.White.copy(alpha = 0.14f)
                )
                Spacer(modifier = Modifier.height(16.dp))
            } else {
                HorizontalDivider(color = Color.White.copy(alpha = 0.10f), thickness = 0.5.dp)
                Spacer(modifier = Modifier.height(14.dp))
            }

            // Scrollable Changelog Body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(weight = 1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.Start
            ) {
                // Tinted Glass Release Banner
                val bannerShape = RoundedCornerShape(20.dp)
                val glowColor = if (isDownloaded) readyGreen else accent
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .appGlass(shape = bannerShape, tier = GlassTier.SUBTLE, sampleBackdrop = false)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    glowColor.copy(alpha = 0.24f),
                                    Color.Transparent
                                )
                            ),
                            shape = bannerShape
                        )
                        .padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.app_logo_mark),
                            contentDescription = "Lyra Logo",
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .border(0.85.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Lyra Music",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(glowColor.copy(alpha = 0.22f))
                                        .border(0.5.dp, glowColor.copy(alpha = 0.45f), CircleShape)
                                        .padding(horizontal = 9.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = updateInfo.latestVersionName,
                                        color = if (isDownloaded) readyGreen else Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    )
                                }
                                Text(
                                    text = if (updateInfo.releaseNotes.contains("hotfix", ignoreCase = true)) "Hotfix" else "Release",
                                    color = Color.White.copy(alpha = 0.62f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "What's new",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = Color.White
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Text(
                        text = updateInfo.releaseNotes.ifBlank { "Performance improvements and bug fixes." },
                        fontSize = 13.5.sp,
                        lineHeight = 21.sp,
                        color = Color.White.copy(alpha = 0.88f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Pill Action Buttons
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when {
                    isDownloaded -> {
                        Button(
                            onClick = {
                                val installed = AppUpdateManager.installDownloadedApk(
                                    context = context,
                                    versionName = updateInfo.latestVersionName
                                )
                                if (!installed) {
                                    Toast.makeText(context, "Installer failed. Opening browser...", Toast.LENGTH_SHORT).show()
                                    AppUpdateManager.openDownloadUrl(context, updateInfo.downloadUrl)
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = readyGreen,
                                contentColor = Color.Black
                            )
                        ) {
                            Icon(Icons.Rounded.CheckCircle, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Install Now", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                    }

                    isDownloading -> {
                        Button(
                            onClick = {},
                            enabled = false,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                disabledContainerColor = Color.White.copy(alpha = 0.14f),
                                disabledContentColor = Color.White.copy(alpha = 0.72f)
                            )
                        ) {
                            Text("Downloading (${(safeProgress * 100).toInt()}%)...", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                    }

                    else -> {
                        Button(
                            onClick = {
                                isDownloading = true
                                scope.launch {
                                    AppUpdateManager.downloadUpdateApk(
                                        context = context,
                                        url = updateInfo.downloadUrl,
                                        versionName = updateInfo.latestVersionName,
                                        onProgress = { p -> downloadProgress = p.coerceIn(0f, 1f) },
                                        onComplete = { success ->
                                            isDownloading = false
                                            if (success) {
                                                isDownloaded = true
                                                AppUpdateManager.installDownloadedApk(
                                                    context = context,
                                                    versionName = updateInfo.latestVersionName
                                                )
                                            } else {
                                                Toast.makeText(context, "Download failed. Opening browser...", Toast.LENGTH_SHORT).show()
                                                AppUpdateManager.openDownloadUrl(context, updateInfo.downloadUrl)
                                            }
                                        }
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Color.Black
                            )
                        ) {
                            Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Update Now", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                    }
                }

                if (!isDownloading) {
                    TextButton(
                        onClick = onDismiss,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth().height(42.dp)
                    ) {
                        Text(
                            text = "Later",
                            color = Color.White.copy(alpha = 0.68f),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\AppUpdateDialog.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\AppUpdateManager.kt =====
package com.deep.musicplayer

import android.R
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import android.os.Environment
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val isUpdateAvailable: Boolean,
    val latestVersionName: String,
    val latestVersionCode: Int,
    val releaseNotes: String,
    val downloadUrl: String
)

object AppUpdateManager {
    private const val TAG = "AppUpdateManager"
    private const val GITHUB_RELEASE_URL = "https://api.github.com/repos/deepranjan71/LyraMusic-Releases/releases/latest"

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    suspend fun checkForUpdates(currentVersionCode: Int = 410): AppUpdateInfo = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(GITHUB_RELEASE_URL)
                .addHeader("User-Agent", "LyraMusicApp")
                .build()

            val response = client.newCall(request).execute()
            val body = response.body?.string().orEmpty()
            if (body.isNotBlank() && !body.contains("Not Found")) {
                val json = JSONObject(body)
                val tagName = json.optString("tag_name", "v4.1.0-beta")
                val rawNum = tagName.filter { it.isDigit() }.toIntOrNull() ?: 410
                val latestCode = if (rawNum in 1..99) rawNum * 10 else rawNum
                val notes = json.optString("body", "New features, UI improvements, and 120 FPS gesture optimizations.")
                val assets = json.optJSONArray("assets")
                var apkUrl = json.optString("html_url", "https://github.com/deepranjan71/LyraMusic-Releases/releases")
                if (assets != null && assets.length() > 0) {
                    for (i in 0 until assets.length()) {
                        val assetUrl = assets.getJSONObject(i).optString("browser_download_url")
                        if (assetUrl.contains(".apk")) {
                            apkUrl = assetUrl
                            break
                        }
                    }
                }

                val isAvailable = latestCode > currentVersionCode
                Log.d(TAG, "GitHub release check: latestCode=$latestCode, currentCode=$currentVersionCode, isAvailable=$isAvailable")
                return@withContext AppUpdateInfo(
                    isUpdateAvailable = isAvailable,
                    latestVersionName = tagName,
                    latestVersionCode = latestCode,
                    releaseNotes = notes,
                    downloadUrl = apkUrl
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "GitHub release check error: ${e.message}")
        }

        // Default: Up to date (isUpdateAvailable = false)
        AppUpdateInfo(
            isUpdateAvailable = false,
            latestVersionName = "v4.5.0-beta",
            latestVersionCode = currentVersionCode,
            releaseNotes = "You are using the latest version of Lyra Music (v4.5.0-beta).",
            downloadUrl = "https://github.com/deepranjan71/LyraMusic-Releases/releases"
        )
    }

    fun showUpdateNotification(context: Context, info: AppUpdateInfo) {
        if (!info.isUpdateAvailable) return

        val channelId = "lyra_software_updates_channel"
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Software Updates",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifications for new Lyra Music app updates"
            }
            notificationManager.createNotificationChannel(channel)
        }

        val downloadIntent = Intent(Intent.ACTION_VIEW, Uri.parse(info.downloadUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            101,
            downloadIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_dialog_info)
            .setContentTitle("🎉 New Update ${info.latestVersionName} Available!")
            .setContentText("Tap to download and install the latest Lyra Music build.")
            .setStyle(NotificationCompat.BigTextStyle().bigText("${info.releaseNotes}\n\nTap to download APK."))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        try {
            notificationManager.notify(1001, notification)
            Log.d(TAG, "Successfully posted Update Available notification for ${info.latestVersionName}")
        } catch (e: Exception) {
            Log.w(TAG, "Error posting update notification: ${e.message}")
        }
    }

    fun openDownloadUrl(context: Context, downloadUrl: String) {
        if (downloadUrl.isNotBlank()) {
            try {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun getDownloadedApkFile(context: Context, versionName: String): File {
        return File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "LyraMusic-$versionName.apk")
    }

    fun verifySha256(file: File, expectedSha256: String?): Boolean {
        if (!file.exists() || file.length() < 100_000L) return false
        if (expectedSha256.isNullOrBlank()) return true
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(8192)
                var bytesRead: Int
                while (input.read(buffer).also { bytesRead = it } != -1) {
                    digest.update(buffer, 0, bytesRead)
                }
            }
            val computed = digest.digest().joinToString("") { "%02x".format(it) }
            computed.equals(expectedSha256.trim(), ignoreCase = true)
        } catch (_: Exception) {
            false
        }
    }

    fun isApkDownloaded(context: Context, versionName: String): Boolean {
        val f = getDownloadedApkFile(context, versionName)
        return verifySha256(f, null)
    }

    fun installDownloadedApk(context: Context, versionName: String, expectedSha256: String? = null): Boolean {
        return try {
            val file = getDownloadedApkFile(context, versionName)
            if (!verifySha256(file, expectedSha256)) return false
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.provider",
                file
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    suspend fun downloadUpdateApk(
        context: Context,
        url: String,
        versionName: String,
        onProgress: (Float) -> Unit,
        onComplete: (Boolean) -> Unit
    ) = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url(url).build()
            val response = client.newCall(request).execute()
            if (!response.isSuccessful) {
                withContext(Dispatchers.Main) { onComplete(false) }
                return@withContext
            }

            val body = response.body ?: run {
                withContext(Dispatchers.Main) { onComplete(false) }
                return@withContext
            }

            val contentLength = body.contentLength()
            val file = getDownloadedApkFile(context, versionName)

            body.byteStream().use { input ->
                FileOutputStream(file).use { output ->
                    val buffer = ByteArray(8 * 1024)
                    var bytesRead: Int
                    var totalBytesRead: Long = 0
                    var lastProgress = 0f

                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                        totalBytesRead += bytesRead

                        if (contentLength > 0) {
                            val progress = totalBytesRead.toFloat() / contentLength.toFloat()
                            if (progress - lastProgress >= 0.01f || progress == 1f) {
                                lastProgress = progress
                                withContext(Dispatchers.Main) {
                                    onProgress(progress)
                                }
                            }
                        }
                    }
                }
            }

            withContext(Dispatchers.Main) {
                onComplete(true)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            withContext(Dispatchers.Main) { onComplete(false) }
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\AppUpdateManager.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ArtistCredits.kt =====
package com.deep.musicplayer

/**
 * ArtistCredit - Represents an individual artist credited on a track
 */
data class ArtistCredit(
    val name: String,
    val browseId: String? = null
)

object ArtistCreditParser {
    private val SEPARATORS_REGEX = Regex("(?i)\\s*(?:,|&|\\band\\b|\\bft\\.?\\b|\\bfeat\\.?\\b|\\bfeaturing\\b)\\s*")

    /**
     * Splits an artist byline string into individual credited artist objects.
     * e.g. "Drake, Future & Metro Boomin" -> [ArtistCredit("Drake"), ArtistCredit("Future"), ArtistCredit("Metro Boomin")]
     */
    fun parseCredits(artistByline: String): List<ArtistCredit> {
        val trimmed = artistByline.trim()
        if (trimmed.isBlank()) return emptyList()

        val names = trimmed.split(SEPARATORS_REGEX)
            .map { it.trim() }
            .filter { it.isNotBlank() }

        if (names.isEmpty()) {
            return listOf(ArtistCredit(name = trimmed))
        }

        return names.map { name ->
            ArtistCredit(name = name)
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ArtistCredits.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ArtistDetailScreen.kt =====
package com.deep.musicplayer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.deep.musicplayer.data.innertube.ParsedArtistPage
import com.deep.musicplayer.data.innertube.toArtist
import com.deep.musicplayer.ui.applemusic.AppleTrack
import com.deep.musicplayer.ui.applemusic.ArtistScreen
import com.deep.musicplayer.ui.applemusic.ArtistUi
import dev.chrisbanes.haze.HazeState

@Composable
fun ArtistDetailScreen(
    artist: Artist,
    onBack: () -> Unit,
    onTrackSelected: (List<Track>, Int) -> Unit,
    onAlbumSelected: (Album) -> Unit = {},
    onArtistSelected: (Artist) -> Unit = {}
) {
    val context = LocalContext.current
    val cachedPage = remember(artist.name) { ArtistPageCache.getPage(artist.name) }
    val cachedCatalog = remember(artist.name) { ArtistPageCache.getCatalog(artist.name) }

    var parsedPage by remember(artist.name) { mutableStateOf<ParsedArtistPage?>(cachedPage) }
    var artistCatalog by remember(artist.name) { mutableStateOf(cachedCatalog ?: ArtistCatalog()) }
    var isLoading by remember(artist.name) { mutableStateOf(cachedPage == null && cachedCatalog == null) }

    val isFollowed = FollowedArtistsManager.isFollowed(artist.name)

    LaunchedEffect(artist.name, artist.id) {
        if (cachedPage == null && cachedCatalog == null) {
            isLoading = true
        }

        val page = MusicRepository.getArtistPageByNameOrId(artist.name, artist.id)
        if (page != null) {
            parsedPage = page
            ArtistPageCache.putPage(artist.name, page)
        }
        val catalog = MusicRepository.getArtistCatalog(artist.name)
        if (catalog.topSongs.isNotEmpty() || catalog.albums.isNotEmpty()) {
            artistCatalog = catalog
            ArtistPageCache.putCatalog(artist.name, catalog)
        }

        isLoading = false
    }

    val page = parsedPage
    val topSongs = page?.topSongs?.ifEmpty { artistCatalog.topSongs } ?: artistCatalog.topSongs
    val albums = page?.albums?.ifEmpty { artistCatalog.albums } ?: artistCatalog.albums
    val singles = page?.singles?.ifEmpty { artistCatalog.singles } ?: artistCatalog.singles
    val featured = page?.featuredPlaylists?.ifEmpty { artistCatalog.featuredOn } ?: artistCatalog.featuredOn
    val similar = page?.similarArtists?.map { it.toArtist() }?.ifEmpty { artistCatalog.similarArtists } ?: artistCatalog.similarArtists

    val knownTrack = topSongs.firstOrNull()?.title

    val artworkRepo = remember { ArtworkRepository.getInstance(context) }
    val artistArtState by rememberArtistArt(artworkRepo, artist.name, knownTrack = knownTrack, fallbackUrl = artist.imageUrl.takeIf { it.isNotBlank() })
    val photoUrl = page?.photoUrl ?: artistArtState?.url ?: artist.imageUrl

    val dominantColors = rememberDominantColors(
        context = context,
        artworkUri = photoUrl,
        defaultColors = DominantColors(primary = Color(0xFF1E293B), accent = Color(0xFF1ED760))
    )

    if (isLoading) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            LyraWaveformLoading(maxHeight = 36.dp)
        }
    } else {
        val libraryTracks = LikedSongsManager.likedTracks.value.filter { it.artist.contains(artist.name, ignoreCase = true) }
        val libraryAlbums = libraryTracks.map { trk ->
            Album(
                id = trk.id,
                title = trk.title,
                artist = trk.artist,
                coverUrl = trk.thumbnailUrl,
                year = "From your library"
            )
        }.distinctBy { it.title }

        val appleTracks = topSongs.map { trk ->
            AppleTrack(
                id = trk.id,
                title = trk.title,
                artist = trk.artist,
                art = trk.thumbnailUrl,
                explicit = false,
                plays = null,
                saved = LikedSongsManager.isLiked(trk)
            )
        }

        val yearRegex = Regex("\\b(19\\d{2}|20\\d{2})\\b")
        val allAlbums = albums
            .distinctBy { it.title.lowercase().trim() }
            .sortedByDescending { album ->
                yearRegex.find(album.year.ifBlank { album.title })?.value?.toIntOrNull() ?: 0
            }

        val allSingles = singles
            .distinctBy { it.title.lowercase().trim() }
            .sortedByDescending { single ->
                yearRegex.find(single.year.ifBlank { single.title })?.value?.toIntOrNull() ?: 0
            }

        val latestReleaseAppleTrack = page?.latestRelease?.let { trk ->
            AppleTrack(
                id = trk.id,
                title = trk.title,
                artist = page.name.ifBlank { artist.name },
                art = trk.thumbnailUrl,
                explicit = false,
                plays = null,
                saved = LikedSongsManager.isLiked(trk)
            )
        }

        val topRecentAlbum = allAlbums.firstOrNull() ?: allSingles.firstOrNull() ?: artistCatalog.recentRelease

        val artistUi = ArtistUi(
            name = page?.name?.ifBlank { artist.name } ?: artist.name,
            monthlyListeners = page?.monthlyListeners ?: "Popular Artist",
            photo = photoUrl,
            avatar = photoUrl,
            seed = dominantColors.primary,
            likedCount = libraryTracks.size,
            following = isFollowed,
            popular = appleTracks,
            latestRelease = latestReleaseAppleTrack,
            recentAlbum = topRecentAlbum,
            albums = allAlbums,
            singles = allSingles,
            fromLibrary = libraryAlbums,
            featuredOn = featured,
            artistPlaylists = artistCatalog.artistPlaylists,
            similarArtists = similar,
            bio = page?.description?.ifBlank { artistCatalog.bio } ?: artistCatalog.bio
        )

        val hazeState = remember { HazeState() }

        ArtistScreen(
            artist = artistUi,
            albums = artistUi.albums,
            nowPlayingId = QueueManager.currentTrack?.id,
            isPlaying = true,
            haze = hazeState,
            accent = dominantColors.accent,
            onBack = onBack,
            onPlayPause = {
                if (topSongs.isNotEmpty()) {
                    onTrackSelected(topSongs, 0)
                }
            },
            onShuffle = {
                if (topSongs.isNotEmpty()) {
                    onTrackSelected(topSongs.shuffled(), 0)
                }
            },
            onToggleFollow = { FollowedArtistsManager.toggleFollow(artist) },
            onTrackClick = { appleTrack ->
                val foundIndex = topSongs.indexOfFirst { it.id == appleTrack.id }
                if (foundIndex != -1) {
                    onTrackSelected(topSongs, foundIndex)
                }
            },
            onAlbumClick = onAlbumSelected,
            onArtistClick = onArtistSelected
        )
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ArtistDetailScreen.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ArtistPageCache.kt =====
package com.deep.musicplayer

import com.deep.musicplayer.data.innertube.ParsedArtistPage
import java.util.concurrent.ConcurrentHashMap

/**
 * In-memory cache for Artist Pages & Catalog details.
 * Prevents loading spinners when navigating back to or re-opening an artist page.
 */
object ArtistPageCache {
    private val pageCache = ConcurrentHashMap<String, ParsedArtistPage>()
    private val catalogCache = ConcurrentHashMap<String, ArtistCatalog>()

    private fun normalizeKey(name: String): String =
        name.lowercase().trim().replace(Regex("[^a-z0-9]"), "")

    fun getPage(artistName: String): ParsedArtistPage? {
        val key = normalizeKey(artistName)
        return if (key.isNotBlank()) pageCache[key] else null
    }

    fun putPage(artistName: String, page: ParsedArtistPage) {
        val key = normalizeKey(artistName)
        if (key.isNotBlank() && (page.topSongs.isNotEmpty() || page.albums.isNotEmpty())) {
            pageCache[key] = page
        }
    }

    fun getCatalog(artistName: String): ArtistCatalog? {
        val key = normalizeKey(artistName)
        return if (key.isNotBlank()) catalogCache[key] else null
    }

    fun putCatalog(artistName: String, catalog: ArtistCatalog) {
        val key = normalizeKey(artistName)
        if (key.isNotBlank() && (catalog.topSongs.isNotEmpty() || catalog.albums.isNotEmpty())) {
            catalogCache[key] = catalog
        }
    }

    fun clear() {
        pageCache.clear()
        catalogCache.clear()
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ArtistPageCache.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ArtistRadioQueue.kt =====
package com.deep.musicplayer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ArtistRadioQueue(
    val artistName: String,
    val initialTrack: Track? = null
) : Queue {
    override val title: String = "$artistName Radio"
    override val preloadTrack: Track? = initialTrack

    override suspend fun getInitialStatus(): Queue.Status = withContext(Dispatchers.IO) {
        val radioTracks = RecommendationEngine.generateArtistRadio(artistName)
        val combined = if (initialTrack != null) {
            (listOf(initialTrack) + radioTracks.filter { it.id != initialTrack.id }).distinctBy { it.id }
        } else {
            radioTracks
        }
        Queue.Status(
            title = title,
            tracks = combined,
            startIndex = 0
        )
    }

    override fun hasNextPage(): Boolean = true

    override suspend fun nextPage(): List<Track> = withContext(Dispatchers.IO) {
        val radioTracks = RecommendationEngine.generateArtistRadio(artistName)
        radioTracks.shuffled()
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ArtistRadioQueue.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ArtworkRepository.kt =====
package com.deep.musicplayer

import android.content.Context
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.deep.musicplayer.ui.applemusic.hiRes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

// ---------------------------------------------------------------------------
// Model
// ---------------------------------------------------------------------------

/** [seedArgb] is a ready-made dominant color when the source provides one (Apple does). */
data class Art(val url: String, val seedArgb: Int? = null, val source: String)

val Art.seedColor: Color? get() = seedArgb?.let { Color(it) }

interface ArtSource {
    val name: String
    suspend fun album(artist: String, album: String): Art?
    /** [knownTrack]: a song title we KNOW this artist made. Lets a source avoid same-name artists. */
    suspend fun artist(name: String, knownTrack: String? = null): Art?
    suspend fun track(artist: String, title: String): Art? = album(artist, title)
}

fun cleanYouTubeArt(url: String?, px: Int = 1200): String? {
    if (url.isNullOrBlank()) return null
    return when {
        url.contains("googleusercontent.com") || url.contains("ggpht.com") -> {
            if (url.contains("=w") || url.contains("=s")) {
                url.replace(Regex("=(w\\d+-h\\d+|s\\d+)[^?]*$"), "=w$px-h$px-l90-rj")
                    .replace(Regex("=w\\d+-h\\d+"), "=w$px-h$px-l90-rj")
            } else {
                "$url=w$px-h$px-l90-rj"
            }
        }
        url.contains("i.ytimg.com") || url.contains("img.youtube.com") -> {
            if (url.contains("default")) {
                url.replace(Regex("/(sd|hq|mq|hq720)?default\\.jpg"), "/maxresdefault.jpg")
            } else url
        }
        else -> url
    }
}

private const val SIZE = 1200

// ---------------------------------------------------------------------------
// Helpers
// ---------------------------------------------------------------------------

internal class Http(private val client: OkHttpClient) {
    suspend fun getJson(url: HttpUrl, headers: Map<String, String> = emptyMap()): JSONObject? =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }.build()
                client.newCall(req).execute().use { r ->
                    if (r.isSuccessful) r.body?.string()?.let(::JSONObject) else null
                }
            }.getOrNull()
        }
}

internal fun norm(s: String): String {
    val n = s.lowercase()
        .replace(Regex("\\(.*?\\)|\\[.*?]"), " ")        // drop "(Deluxe)", "[Remastered]"
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()
    // Symbol-only names (e.g. "¥$", "!!!") must not collapse to one shared empty cache key.
    return n.ifEmpty { s.lowercase().trim() }
}

/**
 * YouTube-style names -> names the music services know.
 * Returns the full cleaned name first, then the primary artist of a collab, e.g.
 * "Tame Impala - Topic" -> ["Tame Impala"], "Arijit Singh, Pritam" -> ["Arijit Singh, Pritam", "Arijit Singh"].
 */
internal fun artistCandidates(raw: String): List<String> {
    val base = raw.trim()
        .replace(Regex("(?i)\\s*-\\s*topic$"), "")
        .replace(Regex("(?i)\\s*(official artist channel|official|vevo)$"), "")
        .trim().ifEmpty { raw.trim() }
    val primary = base.split(Regex("(?i)\\s*(,|&|\\bfeat\\.?\\s|\\bft\\.?\\s|\\bfeaturing\\b)\\s*")).first().trim()
    return listOf(base, primary).filter { it.isNotEmpty() }.distinct()
}

/** Loose match so "Swimming" matches "Swimming (Deluxe)", but "Love" doesn't match "Lovesick Blues". */
internal fun sameName(a: String, b: String): Boolean {
    val x = norm(a); val y = norm(b)
    if (x.isEmpty() || y.isEmpty()) return false
    return x == y
}

private inline fun JSONArray.firstOrNull(predicate: (JSONObject) -> Boolean): JSONObject? {
    for (i in 0 until length()) optJSONObject(i)?.let { if (predicate(it)) return it }
    return null
}

// ---------------------------------------------------------------------------
// Source 1: Apple Music API (needs a developer token; supplies bgColor too)
// ---------------------------------------------------------------------------

class AppleMusicSource internal constructor(
    internal val http: Http,
    private val storefront: String,
    private val token: suspend () -> String?,     // return null to disable this source
) : ArtSource {
    constructor(client: OkHttpClient, storefront: String = "us", token: suspend () -> String?) :
        this(Http(client), storefront, token)

    override val name = "apple"

    private suspend fun search(term: String, type: String): JSONArray? {
        val t = token() ?: return null
        val url = "https://api.music.apple.com/v1/catalog/$storefront/search".toHttpUrl().newBuilder()
            .addQueryParameter("term", term)
            .addQueryParameter("types", type)
            .addQueryParameter("limit", "5")
            .build()
        return http.getJson(url, mapOf("Authorization" to "Bearer $t"))
            ?.optJSONObject("results")?.optJSONObject(type)?.optJSONArray("data")
    }

    private fun toArt(attrs: JSONObject): Art? {
        val aw = attrs.optJSONObject("artwork") ?: return null
        val template = aw.optString("url").takeIf { it.isNotBlank() } ?: return null
        val url = template.replace("{w}", "$SIZE").replace("{h}", "$SIZE")
        val seed = aw.optString("bgColor").takeIf { it.length == 6 }
            ?.let { runCatching { 0xFF000000.toInt() or it.toInt(16) }.getOrNull() }
        return Art(url, seed, name)
    }

    override suspend fun album(artist: String, album: String): Art? =
        search("$artist $album", "albums")
            ?.firstOrNull { o ->
                o.optJSONObject("attributes")?.let { sameName(it.optString("artistName"), artist) && sameName(it.optString("name"), album) } == true
            }?.optJSONObject("attributes")?.let(::toArt)

    /** Artist artwork may be absent or permission-gated: if so this returns null and we fall through. */
    override suspend fun artist(name: String, knownTrack: String?): Art? =
        search(name, "artists")
            ?.firstOrNull { o -> o.optJSONObject("attributes")?.let { sameName(it.optString("name"), name) } == true }
            ?.optJSONObject("attributes")?.let(::toArt)
}

// ---------------------------------------------------------------------------
// Source 2: iTunes Search API (no key; albums only)
// ---------------------------------------------------------------------------

class ITunesSource internal constructor(private val http: Http) : ArtSource {
    constructor(client: OkHttpClient) : this(Http(client))

    override val name = "itunes"

    override suspend fun album(artist: String, album: String): Art? {
        val url = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("term", "$artist $album")
            .addQueryParameter("entity", "album")
            .addQueryParameter("limit", "5")
            .build()
        val hit = http.getJson(url)?.optJSONArray("results")?.firstOrNull {
            sameName(it.optString("artistName"), artist) && sameName(it.optString("collectionName"), album)
        } ?: return null
        val small = hit.optString("artworkUrl100").takeIf { it.isNotBlank() } ?: return null
        return Art(small.replace(Regex("\\d+x\\d+bb"), "${SIZE}x${SIZE}bb"), null, name)
    }

    override suspend fun track(artist: String, title: String): Art? {
        val url = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("term", "$artist $title")
            .addQueryParameter("entity", "song")
            .addQueryParameter("limit", "5")
            .build()
        val json = http.getJson(url) ?: return null
        val results = json.optJSONArray("results") ?: return null
        val candidates = artistCandidates(artist)
        val hit = results.firstOrNull { o ->
            val itunesArtist = o.optString("artistName")
            val aMatch = candidates.any { sameName(itunesArtist, it) } || sameName(itunesArtist, artist)
            val tMatch = sameName(o.optString("trackName"), title) || sameName(o.optString("collectionName"), title)
            aMatch && tMatch
        } ?: return null
        val small = hit.optString("artworkUrl100").takeIf { it.isNotBlank() } ?: return null
        return Art(small.replace(Regex("\\d+x\\d+bb"), "${SIZE}x${SIZE}bb"), null, name)
    }

    override suspend fun artist(name: String, knownTrack: String?): Art? = null     // iTunes has no artist photos
}

// ---------------------------------------------------------------------------
// Source 3: Deezer public API (no key; artist photos + covers)
// ---------------------------------------------------------------------------

class DeezerSource internal constructor(private val http: Http) : ArtSource {
    constructor(client: OkHttpClient) : this(Http(client))

    override val name = "deezer"

    // Deezer serves a generic grey placeholder when it has no picture; its URL has an empty hash segment.
    private fun String.isPlaceholder() = isBlank() || contains("//-") || Regex("/(artist|cover)//").containsMatchIn(this)

    override suspend fun album(artist: String, album: String): Art? {
        val url = "https://api.deezer.com/search/album".toHttpUrl().newBuilder()
            .addQueryParameter("q", "$artist $album").build()
        val hit = http.getJson(url)?.optJSONArray("data")?.firstOrNull {
            sameName(it.optJSONObject("artist")?.optString("name").orEmpty(), artist) &&
                sameName(it.optString("title"), album)
        } ?: return null
        val cover = hit.optString("cover_xl")
        return if (cover.isPlaceholder()) null else Art(cover, null, name)
    }

    override suspend fun track(artist: String, title: String): Art? {
        val url = "https://api.deezer.com/search/track".toHttpUrl().newBuilder()
            .addQueryParameter("q", "$artist $title").build()
        val json = http.getJson(url) ?: return null
        val data = json.optJSONArray("data") ?: return null
        val candidates = artistCandidates(artist)
        val hit = data.firstOrNull { o ->
            val deezerArtist = o.optJSONObject("artist")?.optString("name").orEmpty()
            val aMatch = candidates.any { sameName(deezerArtist, it) } || sameName(deezerArtist, artist)
            val tMatch = sameName(o.optString("title"), title)
            aMatch && tMatch
        } ?: return null
        val cover = hit.optJSONObject("album")?.optString("cover_xl").orEmpty()
        return if (cover.isPlaceholder()) null else Art(cover, null, name)
    }

    override suspend fun artist(name: String, knownTrack: String?): Art? {
        // Best path: go through a track we KNOW this artist made, so same-name artists can't collide.
        if (!knownTrack.isNullOrBlank()) {
            val trackUrl = "https://api.deezer.com/search/track".toHttpUrl().newBuilder()
                .addQueryParameter("q", "artist:\"$name\" track:\"$knownTrack\"").build()
            val owner = http.getJson(trackUrl)?.optJSONArray("data")?.firstOrNull {
                sameName(it.optJSONObject("artist")?.optString("name").orEmpty(), name)
            }?.optJSONObject("artist")
            val pic = owner?.optString("picture_xl").orEmpty()
            if (pic.isNotBlank() && !pic.isPlaceholder()) return Art(pic, null, this.name)
        }

        // Otherwise: among exact-name matches take the most popular (most fans), not just the first.
        val url = "https://api.deezer.com/search/artist".toHttpUrl().newBuilder()
            .addQueryParameter("q", name).build()
        val data = http.getJson(url)?.optJSONArray("data") ?: return null
        var best: JSONObject? = null
        for (i in 0 until data.length()) {
            val o = data.optJSONObject(i) ?: continue
            if (!sameName(o.optString("name"), name)) continue
            if (best == null || o.optInt("nb_fan") > best.optInt("nb_fan")) best = o
        }
        val pic = best?.optString("picture_xl").orEmpty()
        return if (pic.isPlaceholder()) null else Art(pic, null, this.name)
    }
}

// ---------------------------------------------------------------------------
// Cache: memory (LRU) + SharedPreferences so URLs survive restarts
// ---------------------------------------------------------------------------

interface ArtCache {
    fun get(key: String): Art?
    fun put(key: String, art: Art)
}

class MemoryAndPrefsCache(context: Context) : ArtCache {
    private val mem = LruCache<String, Art>(500)
    private val prefs = context.applicationContext.getSharedPreferences("artwork_cache", Context.MODE_PRIVATE)

    override fun get(key: String): Art? = mem.get(key) ?: prefs.getString(key, null)?.let { raw ->
        val p = raw.split('\t')
        if (p.size < 3) null else Art(p[0], p[1].toIntOrNull(), p[2]).also { mem.put(key, it) }
    }

    override fun put(key: String, art: Art) {
        mem.put(key, art)
        prefs.edit().putString(key, "${art.url}\t${art.seedArgb ?: ""}\t${art.source}").apply()
    }
}

// ---------------------------------------------------------------------------
// Repository: cache -> sources in priority order -> optional fallback URL (YouTube)
// ---------------------------------------------------------------------------

class ArtworkRepository(
    private val sources: List<ArtSource>,
    private val cache: ArtCache,
    private val missTtlMs: Long = 6 * 60 * 60 * 1000L,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlight = ConcurrentHashMap<String, Deferred<Art?>>()
    private val missUntil = ConcurrentHashMap<String, Long>()

    private fun albumKey(artist: String, album: String) =
        "v2:album:${norm(artistCandidates(artist).firstOrNull() ?: artist)}|${norm(album)}"
    private fun artistKey(name: String) =
        "v2:artist:${norm(artistCandidates(name).firstOrNull() ?: name)}"
    private fun trackKey(artist: String, title: String) =
        "v2:track:${norm(artistCandidates(artist).firstOrNull() ?: artist)}|${norm(title)}"

    /** Synchronous cache lookup, so UI can show the right image on the first frame. */
    fun peekAlbum(artist: String, album: String): Art? = cache.get(albumKey(artist, album))
    fun peekArtist(name: String): Art? = cache.get(artistKey(name))
    fun peekTrack(artist: String, title: String): Art? = cache.get(trackKey(artist, title))

    suspend fun album(artist: String, album: String, fallbackUrl: String? = null): Art? {
        val names = artistCandidates(artist).ifEmpty { listOf(artist) }
        val cleanFallback = cleanYouTubeArt(fallbackUrl)
        return resolve(albumKey(artist, album), cleanFallback) { source ->
            names.firstNotNullOfOrNull { source.album(it, album) }
        }
    }

    suspend fun artist(name: String, knownTrack: String? = null, fallbackUrl: String? = null): Art? {
        val names = artistCandidates(name).ifEmpty { listOf(name) }
        val cleanFallback = cleanYouTubeArt(fallbackUrl)
        return resolve(artistKey(name), cleanFallback) { source ->
            names.firstNotNullOfOrNull { source.artist(it, knownTrack) }
        }
    }

    suspend fun track(artist: String, title: String, fallbackUrl: String? = null): Art? {
        val names = artistCandidates(artist).ifEmpty { listOf(artist) }
        val cleanFallback = cleanYouTubeArt(fallbackUrl)
        return resolve(trackKey(artist, title), cleanFallback) { source ->
            names.firstNotNullOfOrNull { source.track(it, title) }
        }
    }

    private suspend fun resolve(key: String, fallbackUrl: String?, query: suspend (ArtSource) -> Art?): Art? {
        cache.get(key)?.let { return it }
        val fallback = fallbackUrl?.let { Art(it, null, "youtube") }

        if ((missUntil[key] ?: 0L) > System.currentTimeMillis()) return fallback

        val job = inFlight.getOrPut(key) {
            scope.async {
                var found: Art? = null
                for (s in sources) {
                    found = runCatching { query(s) }.getOrNull()
                    if (found != null) break
                }
                found?.also { cache.put(key, it) }
            }
        }
        val result = try { job.await() } finally { inFlight.remove(key, job) }
        if (result == null) missUntil[key] = System.currentTimeMillis() + missTtlMs
        return result ?: fallback
    }

    companion object {
        private var instance: ArtworkRepository? = null

        fun getInstance(context: Context): ArtworkRepository {
            return instance ?: synchronized(this) {
                instance ?: run {
                    val client = OkHttpClient.Builder().build()
                    val repo = ArtworkRepository(
                        sources = listOf(
                            AppleMusicSource(client, "us") { null },
                            ITunesSource(client),
                            DeezerSource(client)
                        ),
                        cache = MemoryAndPrefsCache(context)
                    )
                    instance = repo
                    repo
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Compose helpers
// ---------------------------------------------------------------------------

@Composable
fun rememberAlbumArt(
    repo: ArtworkRepository, artist: String, album: String, fallbackUrl: String? = null,
): State<Art?> = produceState(
    initialValue = if (SettingsManager.isPreferOfficialArtwork) repo.peekAlbum(artist, album) else cleanYouTubeArt(fallbackUrl, px = 1200)?.let { Art(it, null, "youtube") },
    artist, album, fallbackUrl, SettingsManager.isPreferOfficialArtwork
) {
    if (!SettingsManager.isPreferOfficialArtwork) {
        value = cleanYouTubeArt(fallbackUrl, px = 1200)?.let { Art(it, null, "youtube") }
        return@produceState
    }
    value = repo.album(artist, album, fallbackUrl)
}

@Composable
fun rememberArtistArt(
    repo: ArtworkRepository, name: String, knownTrack: String? = null, fallbackUrl: String? = null,
): State<Art?> = produceState(
    initialValue = if (SettingsManager.isPreferOfficialArtwork) repo.peekArtist(name) else cleanYouTubeArt(fallbackUrl, px = 1200)?.let { Art(it, null, "youtube") },
    name, knownTrack, fallbackUrl, SettingsManager.isPreferOfficialArtwork
) {
    if (!SettingsManager.isPreferOfficialArtwork) {
        value = cleanYouTubeArt(fallbackUrl, px = 1200)?.let { Art(it, null, "youtube") }
        return@produceState
    }
    value = repo.artist(name, knownTrack, fallbackUrl)
}

@Composable
fun rememberArtistPhoto(
    name: String,
    fallbackUrl: String? = null
): State<String?> {
    val context = LocalContext.current
    val repo = remember { ArtworkRepository.getInstance(context) }
    val initialUrl = remember(name, SettingsManager.isPreferOfficialArtwork, fallbackUrl) {
        val cleanFallback = cleanYouTubeArt(fallbackUrl, px = 1200)
        if (!SettingsManager.isPreferOfficialArtwork) return@remember cleanFallback
        repo.peekArtist(name)?.url ?: cleanFallback
    }

    return produceState(initialUrl, name, fallbackUrl, SettingsManager.isPreferOfficialArtwork) {
        val cleanFallback = cleanYouTubeArt(fallbackUrl, px = 1200)
        if (!SettingsManager.isPreferOfficialArtwork) {
            value = cleanFallback
            return@produceState
        }
        val art = repo.artist(name, fallbackUrl = cleanFallback)
        value = art?.url ?: cleanFallback
    }
}

@Composable
fun rememberHighResTrackArt(
    track: Track?,
    fallbackUrl: String? = track?.thumbnailUrl
): State<String?> {
    val context = LocalContext.current
    val repo = remember { ArtworkRepository.getInstance(context) }
    val initialUrl = remember(track?.id, SettingsManager.isPreferOfficialArtwork, fallbackUrl) {
        if (track == null) return@remember null
        val cleanedFallback = cleanYouTubeArt(fallbackUrl ?: track.thumbnailUrl, px = 1200)
        if (!SettingsManager.isPreferOfficialArtwork) return@remember cleanedFallback
        if (track.artist.isBlank() || track.artist.equals("Unknown Artist", true) || track.title.isBlank()) {
            return@remember cleanedFallback
        }
        repo.peekTrack(track.artist, track.title)?.url
            ?: repo.peekAlbum(track.artist, track.title)?.url
            ?: cleanedFallback
    }

    return produceState(initialUrl, track?.id, track?.artist, track?.title, SettingsManager.isPreferOfficialArtwork, fallbackUrl) {
        if (track == null) {
            value = null
            return@produceState
        }
        val cleanedFallback = cleanYouTubeArt(fallbackUrl ?: track.thumbnailUrl, px = 1200)
        if (!SettingsManager.isPreferOfficialArtwork) {
            value = cleanedFallback
            return@produceState
        }
        if (track.artist.isBlank() || track.artist.equals("Unknown Artist", true) || track.title.isBlank()) {
            value = cleanedFallback
            return@produceState
        }
        val studioArt = runCatching {
            repo.track(track.artist, track.title, fallbackUrl = cleanedFallback)
                ?: repo.album(track.artist, track.title, fallbackUrl = cleanedFallback)
        }.getOrNull()
        value = studioArt?.url ?: cleanedFallback
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ArtworkRepository.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\automix\AdvancedAutomixPlanner.kt =====
package com.deep.musicplayer.automix

import com.deep.musicplayer.SettingsManager
import kotlin.math.abs
import kotlin.math.min

enum class TransitionTier {
    BEATMATCHED,
    DJ_ASSISTED,
    PLAIN_CROSSFADE
}

data class TransitionPolicyVerdict(
    val tier: TransitionTier,
    val reasons: List<String>
)

private const val MIN_ANALYSIS_BPM = 40.0
private const val MAX_ANALYSIS_BPM = 220.0
private const val MIN_DJ_CONFIDENCE = 0.2
private const val MIN_BEATMATCH_CONFIDENCE = 0.55
private const val MAX_BEATMATCH_DEVIATION = 0.10

fun assessTransition(
    analysis: TrackAnalysis,
    nextAnalysis: TrackAnalysis,
    expectedTrackId: String? = null,
    expectedNextTrackId: String? = null
): TransitionPolicyVerdict {
    val reasons = mutableListOf<String>()
    val analyses = listOf(analysis, nextAnalysis)

    if (analyses.any { it.status != TrackAnalysis.STATUS_READY }) {
        reasons += "Track analysis is incomplete"
        return TransitionPolicyVerdict(TransitionTier.PLAIN_CROSSFADE, reasons)
    }

    if ((expectedTrackId != null && analysis.trackId != expectedTrackId) ||
        (expectedNextTrackId != null && nextAnalysis.trackId != expectedNextTrackId)
    ) {
        reasons += "Analysis belongs to a different track"
        return TransitionPolicyVerdict(TransitionTier.PLAIN_CROSSFADE, reasons)
    }

    if (analyses.any {
            !it.bpm.isFinite() || it.bpm !in MIN_ANALYSIS_BPM..MAX_ANALYSIS_BPM ||
                !it.beatInterval.isFinite() ||
                it.beatInterval !in (60.0 / MAX_ANALYSIS_BPM)..(60.0 / MIN_ANALYSIS_BPM) ||
                abs(60.0 / it.beatInterval - it.bpm) > 1.0
        }
    ) {
        reasons += "A usable tempo estimate is unavailable"
        return TransitionPolicyVerdict(TransitionTier.PLAIN_CROSSFADE, reasons)
    }

    if (analyses.any { !it.beatConfidence.isFinite() || it.beatConfidence < MIN_DJ_CONFIDENCE }) {
        reasons += "Beat-grid confidence is too low"
        return TransitionPolicyVerdict(TransitionTier.PLAIN_CROSSFADE, reasons)
    }

    val bpmMatch = AutomixCompatibilityAnalyzer.bpmMatch(analysis.bpm, nextAnalysis.bpm)
    val tempoCompatible = abs(bpmMatch.rate - 1.0) <= MAX_BEATMATCH_DEVIATION
    val trustedKeys = analyses.all {
        it.key.isNotBlank() && it.keyConfidence.isFinite() &&
            it.keyConfidence >= MIN_BEATMATCH_CONFIDENCE
    }
    val compatibleKeys = trustedKeys && isKeyCompatible(analysis.key, nextAnalysis.key)
    val trustedBeats = analyses.all { it.beatConfidence >= MIN_BEATMATCH_CONFIDENCE }
    val vocalClash = analysis.vocalProbability > 0.5 && nextAnalysis.vocalProbability > 0.5

    if (trustedBeats && compatibleKeys && !vocalClash && tempoCompatible) {
        return TransitionPolicyVerdict(TransitionTier.BEATMATCHED, emptyList())
    }

    if (!trustedBeats) reasons += "Beat-grid confidence only supports assisted mixing"
    if (!compatibleKeys) reasons += "Harmonic compatibility is unknown or weak"
    if (vocalClash) reasons += "Both tracks have high vocal activity"
    if (!tempoCompatible) reasons += "Tempo difference is too large to beat-match safely"
    return TransitionPolicyVerdict(TransitionTier.DJ_ASSISTED, reasons)
}

fun planTransition(
    analysis: TrackAnalysis,
    nextAnalysis: TrackAnalysis,
    currentTrack: TransitionTrackInfo,
    nextTrack: TransitionTrackInfo,
    currentTime: Double,
    duration: Double,
    mode: CrossfadeMode = CrossfadeMode.SMART,
    advanced: Boolean = false
): TransitionPlan {
    val incomingCueTime = 0.0
    val beatSec = if (analysis.beatInterval > 0) analysis.beatInterval else (60.0 / analysis.bpm)

    if (!advanced) {
        val tempoDiff = abs(analysis.bpm - nextAnalysis.bpm) / analysis.bpm
        val style = if (tempoDiff <= 0.08 && isKeyCompatible(analysis.key, nextAnalysis.key)) {
            TransitionStyle.DJ_BLEND
        } else {
            TransitionStyle.DJ_FILTER
        }

        val requestedIncomingRate = if (style == TransitionStyle.DJ_BLEND) {
            (analysis.bpm / nextAnalysis.bpm).coerceIn(0.92, 1.08)
        } else if (nextAnalysis.bpm > analysis.bpm) {
            (analysis.bpm / nextAnalysis.bpm).coerceIn(0.92, 1.08)
        } else {
            1.0
        }
        val incomingRate = requestedIncomingRate.coerceIn(0.92, 1.08)

        return TransitionPlan(
            transitionStyle = style,
            filterVariant = FilterTransitionVariant.SWEEP,
            incomingPlaybackRate = incomingRate,
            outgoingPlaybackRate = 1.0,
            fadeSeconds = 8.0,
            echoSeconds = 0.0,
            vocalOverlap = (analysis.vocalProbability + nextAnalysis.vocalProbability) / 2.0,
            transitionEnd = analysis.contentEndTime,
            incomingCueTime = incomingCueTime,
            beatSeconds = beatSec,
            phaseLock = false,
            fadeCurve = FadeCurve.EASE_IN_OUT
        )
    }

    val planner = AdvancedAutomixPlanner(SettingsManager.crossfadeDurationSec.toDouble())
    return planner.plan(analysis, 1.0, nextAnalysis, 0.0)
}

class AdvancedAutomixPlanner(private val userMinFadeSec: Double = SettingsManager.crossfadeDurationSec.toDouble()) {

    private val steps = intArrayOf(2, 4, 8, 16, 32)
    private fun floorStep(x: Int) = steps.lastOrNull { it <= x } ?: 0
    private fun ceilStep(x: Double) = steps.firstOrNull { it >= x } ?: steps.last()

    /**
     * @param aSpeed current playback speed of the outgoing track
     * @param notBeforeSec earliest outgoing position allowed for the trigger
     */
    fun plan(a: TrackAnalysis, aSpeed: Double, b: TrackAnalysis, notBeforeSec: Double): TransitionPlan {
        val m = AutomixCompatibilityAnalyzer.bpmMatch(a.bpm * aSpeed, b.bpm)
        val score = AutomixCompatibilityAnalyzer.scoreTransition(a, b).totalScore
        val bar = if (a.beatInterval > 0) a.beatInterval / aSpeed else (240.0 / (a.bpm * aSpeed))
        val keysMatch = isKeyCompatible(a.key, b.key)
        val bothSung = a.vocalProbability > 0.5 && b.vocalProbability > 0.5
        val tempoCompatible = abs(m.rate - 1.0) <= 0.0815

        val canBeatmatch = tempoCompatible && keysMatch && !bothSung &&
            a.downbeats.isNotEmpty() && b.downbeats.isNotEmpty()

        if (canBeatmatch) {
            val poly = listOf(1.0, 0.5, 2.0).none { abs(m.target - it) < 1e-6 }
            val wanted = if (score > 0.85) 16 else if (score > 0.70) 8 else 4
            var bars = maxOf(wanted, ceilStep(userMinFadeSec / bar))     // user setting, snapped UP to bars
            val cap = minOf(
                32,
                (min(a.duration, b.duration) / 2 / bar).toInt()   // half of BOTH songs
            )
            bars = min(bars, floorStep(cap))
            if (poly) bars = min(bars, 2)                                // 3:2 ratios realign rarely

            while (bars >= 2) {
                val fade = bars * bar
                val trig = findTrigger(a, fade, notBeforeSec)
                if (trig != null) {
                    val clash = a.vocalProbability > 0.5 && b.vocalProbability > 0.5
                    if (clash && bars > 4) { bars = 4; continue }        // vocals collide: keep it short
                    return TransitionPlan(
                        transitionStyle = TransitionStyle.DJ_BLEND,
                        filterVariant = FilterTransitionVariant.SWEEP,
                        incomingPlaybackRate = m.rate,
                        outgoingPlaybackRate = 1.0,
                        fadeSeconds = fade,
                        echoSeconds = 0.0,
                        vocalOverlap = (a.vocalProbability + b.vocalProbability) / 2.0,
                        transitionEnd = trig + fade,
                        incomingCueTime = 0.0,
                        beatSeconds = bar,
                        phaseLock = false,
                        fadeCurve = FadeCurve.EASE_IN_OUT
                    )
                }
                bars /= 2
            }
        }
        // Fallback: DJ filter crossfade.
        val filterVariant = when {
            bothSung -> FilterTransitionVariant.SWEEP
            else -> {
                val hash = (a.trackId + b.trackId).hashCode() and 0x7fffffff
                val variants = FilterTransitionVariant.entries
                variants[hash % variants.size]
            }
        }
        val isInstrumentalExit = a.vocalProbability < 0.2
        val echoSec = if (filterVariant == FilterTransitionVariant.ECHO_RIDE && isInstrumentalExit) {
            bar
        } else {
            0.0
        }

        val fade = min(6.0, min(a.duration, b.duration) / 2)
        return TransitionPlan(
            transitionStyle = TransitionStyle.DJ_FILTER,
            filterVariant = filterVariant,
            incomingPlaybackRate = 1.0,
            outgoingPlaybackRate = 1.0,
            fadeSeconds = fade,
            echoSeconds = echoSec,
            vocalOverlap = (a.vocalProbability + b.vocalProbability) / 2.0,
            transitionEnd = a.contentEndTime,
            incomingCueTime = 0.0,
            beatSeconds = bar,
            phaseLock = false,
            fadeCurve = FadeCurve.EASE_IN_OUT
        )
    }

    /** Last downbeat that leaves room for the fade; prefers a 4-bar phrase boundary. */
    private fun findTrigger(a: TrackAnalysis, fadeSec: Double, notBefore: Double): Double? {
        val base = a.downbeats.indexOfFirst { it >= a.audibleStartTime - 1e-3 }.coerceAtLeast(0)
        val ok = a.downbeats.indices.filter {
            a.downbeats[it] >= notBefore && a.downbeats[it] + fadeSec <= a.contentEndTime + 0.05
        }
        return (ok.lastOrNull { (it - base) % 4 == 0 } ?: ok.lastOrNull())?.let { a.downbeats[it] }
    }
}

private val CAMELOT_MAP = mapOf(
    "c major" to "8B", "a minor" to "8A",
    "g major" to "9B", "e minor" to "9A",
    "d major" to "10B", "b minor" to "10A",
    "a major" to "11B", "f♯ minor" to "11A", "f# minor" to "11A",
    "e major" to "12B", "c♯ minor" to "12A", "c# minor" to "12A",
    "b major" to "1B", "g♯ minor" to "1A", "g# minor" to "1A",
    "f♯ major" to "2B", "f# major" to "2B", "d♯ minor" to "2A", "d# minor" to "2A",
    "d♭ major" to "3B", "db major" to "3B", "c♯ major" to "3B", "b♭ minor" to "3A", "bb minor" to "3A",
    "a♭ major" to "4B", "ab major" to "4B", "f minor" to "4A",
    "e♭ major" to "5B", "eb major" to "5B", "c minor" to "5A",
    "b♭ major" to "6B", "bb major" to "6B", "g minor" to "6A",
    "f major" to "7B", "d minor" to "7A"
)

private fun isKeyCompatible(key1: String, key2: String): Boolean {
    if (key1.equals(key2, ignoreCase = true)) return true
    val k1 = key1.trim().lowercase()
    val k2 = key2.trim().lowercase()

    val code1 = CAMELOT_MAP[k1] ?: return false
    val code2 = CAMELOT_MAP[k2] ?: return false

    if (code1 == code2) return true

    val num1 = code1.dropLast(1).toIntOrNull() ?: return false
    val letter1 = code1.last()
    val num2 = code2.dropLast(1).toIntOrNull() ?: return false
    val letter2 = code2.last()

    if (num1 == num2 && letter1 != letter2) return true

    if (letter1 == letter2) {
        val diff = abs(num1 - num2)
        if (diff == 1 || diff == 11) return true
    }

    return false
}

===== END FILE: app\src\main\java\com\deep\musicplayer\automix\AdvancedAutomixPlanner.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\automix\AutomixCompatibilityAnalyzer.kt =====
package com.deep.musicplayer.automix

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round

data class AutomixMatchScore(
    val totalScore: Double,
    val bpmScore: Double,
    val keyScore: Double,
    val vocalScore: Double,
    val reasons: List<String>
)

object AutomixCompatibilityAnalyzer {

    class BpmMatch(val target: Double, val score: Double, val rate: Double)

    private val targets = listOf(
        1.0 to 1.00, 0.5 to 0.95, 2.0 to 0.95,
        1.5 to 0.85, 2.0 / 3 to 0.85,
        4.0 / 3 to 0.80, 0.75 to 0.80
    )

    private val pts = listOf(
        0.0 to 0.0, 0.01 to 0.0, 0.03 to 0.05, 0.05 to 0.12,
        0.08 to 0.25, 0.12 to 0.40, 0.20 to 0.60
    )

    /** Piecewise-linear penalty (no cliffs between buckets). */
    fun penalty(d: Double): Double {
        if (d >= pts.last().first) return (2.5 * d).coerceIn(0.6, 0.9)
        for (i in 1 until pts.size) if (d <= pts[i].first) {
            val (x0, y0) = pts[i - 1]; val (x1, y1) = pts[i]
            return y0 + (y1 - y0) * (d - x0) / (x1 - x0)
        }
        return 0.9
    }

    /** Picks the target ratio with the best FINAL score (not just the smallest deviation). */
    fun bpmMatch(bpmA: Double, bpmB: Double): BpmMatch {
        if (bpmA <= 0.0 || bpmB <= 0.0 || !bpmA.isFinite() || !bpmB.isFinite()) {
            return BpmMatch(1.0, 0.50, 1.0)
        }
        val r = bpmB / bpmA
        var best: BpmMatch? = null
        for ((t, base) in targets) {
            val s = (base - penalty(abs(r / t - 1.0))).coerceIn(0.10, 1.0)
            if (best == null || s > best.score) best = BpmMatch(t, s, rate = t / r)
        }
        return best ?: BpmMatch(1.0, 0.50, 1.0)
    }

    fun calculateBpmScore(bpmA: Double, bpmB: Double, reasons: MutableList<String>? = null): Double {
        val match = bpmMatch(bpmA, bpmB)
        if (reasons != null) {
            val dev = abs(bpmB / bpmA / match.target - 1.0)
            val diffPercent = round(dev * 100).toInt()
            reasons.add("BPM match (${match.target}x, $diffPercent% diff)")
        }
        return match.score
    }

    private val camelot = Regex("^(\\d{1,2})([ABab])$")
    private fun parse(k: String?) = k?.trim()?.let { camelot.matchEntire(it) }
        ?.let { it.groupValues[1].toInt() to it.groupValues[2].uppercase() }

    fun calculateKeyScore(a: String?, b: String?, reasons: MutableList<String>? = null): Double {
        val code1 = toCamelotCode(a)
        val code2 = toCamelotCode(b)
        val (n1, l1) = parse(code1) ?: run {
            reasons?.add("Unknown key signature")
            return 0.60
        }
        val (n2, l2) = parse(code2) ?: run {
            reasons?.add("Unknown key signature")
            return 0.60
        }
        val fwd = ((n2 - n1) % 12 + 12) % 12
        val step = min(fwd, 12 - fwd)
        val same = l1 == l2
        val score = when {
            step == 0 -> {
                reasons?.add("Perfect Key Match ($code1)")
                1.00                    // exact or relative major/minor
            }
            same && fwd == 1 -> {
                reasons?.add("Energy Boost Key Transition ($code1 ➔ $code2)")
                0.95             // energy boost
            }
            same && fwd == 11 -> {
                reasons?.add("Energy Drop Key Transition ($code1 ➔ $code2)")
                0.90            // energy drop
            }
            step == 1 -> {
                reasons?.add("Harmonic Diagonal Key Transition ($code1 ↔ $code2)")
                0.85                    // diagonal mode shift
            }
            same && fwd == 2 -> {
                reasons?.add("2-Step Energy Boost ($code1 ➔ $code2)")
                0.75             // +2 "energy boost" trick
            }
            step == 2 -> 0.70
            same && fwd == 7 -> {
                reasons?.add("1-Semitone Modulation ($code1 ➔ $code2)")
                0.65             // semitone up
            }
            else -> {
                reasons?.add("Key shift ($code1 ➔ $code2)")
                (0.55 - 0.05 * (step - 3)).coerceAtLeast(0.30)
            }
        }
        return score
    }

    fun calculateVocalScore(v1: Double, v2: Double, reasons: MutableList<String>? = null): Double {
        return if (v1 > 0.5 && v2 > 0.5) {
            reasons?.add("Both tracks have high vocal activity")
            0.70
        } else {
            1.00
        }
    }

    /** Weighted geometric mean: one terrible factor drags the whole score down. */
    fun scoreTransition(current: TrackAnalysis, candidate: TrackAnalysis): AutomixMatchScore {
        val reasons = mutableListOf<String>()
        val s = calculateBpmScore(current.bpm, candidate.bpm, reasons)
        val k = calculateKeyScore(current.key, candidate.key, reasons)
        val v = calculateVocalScore(current.vocalProbability, candidate.vocalProbability, reasons)
        val total = (s.pow(0.50) * k.pow(0.35) * v.pow(0.15)).coerceIn(0.0, 1.0)
        return AutomixMatchScore(
            totalScore = total,
            bpmScore = s,
            keyScore = k,
            vocalScore = v,
            reasons = reasons
        )
    }

    private val CAMELOT_MAP = mapOf(
        "c major" to "8B", "a minor" to "8A",
        "g major" to "9B", "e minor" to "9A",
        "d major" to "10B", "b minor" to "10A",
        "a major" to "11B", "f♯ minor" to "11A", "f# minor" to "11A",
        "e major" to "12B", "c♯ minor" to "12A", "c# minor" to "12A",
        "b major" to "1B", "g♯ minor" to "1A", "g# minor" to "1A",
        "f♯ major" to "2B", "f# major" to "2B", "d♯ minor" to "2A", "d# minor" to "2A",
        "d♭ major" to "3B", "db major" to "3B", "c♯ major" to "3B", "b♭ minor" to "3A", "bb minor" to "3A",
        "a♭ major" to "4B", "ab major" to "4B", "f minor" to "4A",
        "e♭ major" to "5B", "eb major" to "5B", "c minor" to "5A",
        "b♭ major" to "6B", "bb major" to "6B", "g minor" to "6A",
        "f major" to "7B", "d minor" to "7A"
    )

    fun toCamelotCode(key: String?): String? {
        if (key.isNullOrBlank()) return null
        val trimmed = key.trim()
        if (trimmed.matches(Regex("^(1[0-2]|[1-9])[ABab]$"))) {
            return trimmed.uppercase()
        }
        return CAMELOT_MAP[trimmed.lowercase()]
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\automix\AutomixCompatibilityAnalyzer.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\automix\AutomixEngine.kt =====
package com.deep.musicplayer.automix

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.deep.musicplayer.QueueManager
import com.deep.musicplayer.SettingsManager
import com.deep.musicplayer.Track
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.LinkedHashMap
import java.util.Locale
import kotlin.math.abs

object AnalysisCache {
    private const val PREFS_NAME = "automix_analysis"
    // v2: tempo analysis now has fine resolution; drop old coarse cached results
    private const val PREFS_KEY = "track_analyses_v2"
    private const val MAX_ENTRIES = 40
    private val gson = Gson()
    private val analyses = LinkedHashMap<String, TrackAnalysis>(16, 0.75f, true)
    private var preferences: SharedPreferences? = null

    var updateTrigger by mutableIntStateOf(0)
        private set

    @Synchronized
    fun init(context: Context) {
        if (preferences != null) return
        preferences = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = preferences?.getString(PREFS_KEY, null) ?: return
        runCatching {
            val type = object : TypeToken<Map<String, TrackAnalysis>>() {}.type
            analyses.putAll(gson.fromJson<Map<String, TrackAnalysis>>(saved, type).orEmpty())
            while (analyses.size > MAX_ENTRIES) analyses.remove(analyses.keys.first())
        }.onFailure {
            Log.w("AnalysisCache", "Could not restore saved track analyses", it)
        }
    }

    @Synchronized
    fun get(id: String): TrackAnalysis? {
        @Suppress("UNUSED_VARIABLE")
        val trigger = updateTrigger
        return analyses[id]
    }

    @Synchronized
    fun put(id: String, analysis: TrackAnalysis) {
        if (analysis.status != TrackAnalysis.STATUS_READY) return
        analyses[id] = analysis
        while (analyses.size > MAX_ENTRIES) analyses.remove(analyses.keys.first())
        updateTrigger++
        preferences?.edit()?.putString(PREFS_KEY, gson.toJson(analyses))?.apply()
    }
}

data class AutomixSchedule(
    val plan: TransitionPlan,
    val fadeMs: Long,
    val triggerMs: Long,
    val startCueMs: Long
)

object AutomixEngine {
    private const val TAG = "AutomixEngine"
    const val LEAD_MS = 250L

    fun analyzeTrack(track: Track?): TrackAnalysis {
        if (track == null) {
            return TrackAnalysis(
                status = TrackAnalysis.STATUS_PENDING,
                trackId = "empty",
                duration = 200.0,
                beatConfidence = 0.0,
                keyConfidence = 0.0
            )
        }

        return AnalysisCache.get(track.id) ?: TrackAnalysis(
            status = TrackAnalysis.STATUS_PENDING,
            trackId = track.id,
            duration = if (track.durationMs > 0) track.durationMs.toDouble() / 1000.0 else 200.0,
            beatConfidence = 0.0,
            keyConfidence = 0.0
        )
    }

    /**
     * Gets cached analysis if available, or generates a high-confidence metadata/hash estimate
     * so candidate tracks can be scored and ranked for DJ Automix selection even before playback.
     */
    fun getOrEstimateAnalysis(track: Track?): TrackAnalysis {
        if (track == null) {
            return TrackAnalysis(
                status = TrackAnalysis.STATUS_PENDING,
                trackId = "empty",
                duration = 200.0,
                beatConfidence = 0.0,
                keyConfidence = 0.0
            )
        }

        val cached = AnalysisCache.get(track.id)
        if (cached != null && cached.status == TrackAnalysis.STATUS_READY) {
            return cached
        }

        // Parse BPM and Key from title or artist if available
        val (parsedBpm, parsedKey) = parseBpmAndKeyFromText("${track.title} ${track.artist}")
        val durationSec = if (track.durationMs > 0) track.durationMs.toDouble() / 1000.0 else 200.0

        if (parsedBpm != null || parsedKey != null) {
            val bpm = parsedBpm ?: 120.0
            val key = parsedKey ?: "C major"
            return TrackAnalysis(
                status = TrackAnalysis.STATUS_READY,
                trackId = track.id,
                duration = durationSec,
                bpm = bpm,
                beatInterval = 60.0 / bpm,
                beatConfidence = 0.85,
                firstBeat = 0.5,
                key = key,
                keyConfidence = 0.85,
                audibleStartTime = 0.5,
                contentEndTime = (durationSec - 2.0).coerceAtLeast(0.0),
                mixInTime = 0.5
            )
        }

        // Deterministic pseudo-analysis based on track ID hash code for un-analyzed tracks
        val hash = abs(track.id.hashCode())
        val defaultBpms = listOf(118.0, 120.0, 122.0, 124.0, 126.0, 128.0, 130.0, 95.0, 100.0, 105.0)
        val defaultKeys = listOf(
            "C major", "G major", "D major", "A major", "E major",
            "A minor", "E minor", "B minor", "F# minor", "C# minor",
            "F major", "Bb major", "Eb major", "D minor", "G minor"
        )

        val estimatedBpm = defaultBpms[hash % defaultBpms.size]
        val estimatedKey = defaultKeys[(hash / defaultBpms.size) % defaultKeys.size]

        return TrackAnalysis(
            status = TrackAnalysis.STATUS_READY,
            trackId = track.id,
            duration = durationSec,
            bpm = estimatedBpm,
            beatInterval = 60.0 / estimatedBpm,
            beatConfidence = 0.70,
            firstBeat = 0.5,
            key = estimatedKey,
            keyConfidence = 0.70,
            audibleStartTime = 0.5,
            contentEndTime = (durationSec - 2.0).coerceAtLeast(0.0),
            mixInTime = 0.5
        )
    }

    private fun parseBpmAndKeyFromText(text: String): Pair<Double?, String?> {
        var bpm: Double? = null
        var key: String? = null

        val bpmRegex = Regex("(?i)\\b(\\d{2,3}(?:\\.\\d+)?)\\s*bpm\\b")
        val bpmMatch = bpmRegex.find(text)
        if (bpmMatch != null) {
            bpm = bpmMatch.groupValues[1].toDoubleOrNull()
        }

        val camelotRegex = Regex("(?i)\\b(1[0-2]|[1-9])[AB]\\b")
        val camelotMatch = camelotRegex.find(text)
        if (camelotMatch != null) {
            key = camelotMatch.value.uppercase()
        }

        return Pair(bpm, key)
    }

    fun buildSchedule(
        analysis: TrackAnalysis,
        nextAnalysis: TrackAnalysis,
        currentTrackInfo: TransitionTrackInfo,
        nextTrackInfo: TransitionTrackInfo,
        durationMs: Long
    ): AutomixSchedule {
        val verdict = assessTransition(
            analysis,
            nextAnalysis,
            expectedTrackId = currentTrackInfo.trackId,
            expectedNextTrackId = nextTrackInfo.trackId
        )
        val isPlainFallback = verdict.tier == TransitionTier.PLAIN_CROSSFADE

        if (isPlainFallback) {
            runCatching { Log.i(TAG, "⚡ Automix analysis pending for ${currentTrackInfo.trackId}; falling back to smooth equal-power crossfade") }
        }

        val plan = if (isPlainFallback) {
            TransitionPlan(
                transitionStyle = TransitionStyle.EQUAL_POWER,
                incomingPlaybackRate = 1.0,
                outgoingPlaybackRate = 1.0,
                fadeSeconds = SettingsManager.crossfadeDurationSec.toDouble(),
                transitionEnd = (durationMs / 1000.0 - 2.0).coerceAtLeast(0.0),
                incomingCueTime = 0.0,
                beatSeconds = 0.0,
                phaseLock = false,
                fadeCurve = FadeCurve.EASE_IN_OUT
            )
        } else {
            val planned = planTransition(
                analysis = analysis,
                nextAnalysis = nextAnalysis,
                currentTrack = currentTrackInfo,
                nextTrack = nextTrackInfo,
                currentTime = 0.0,
                duration = durationMs.toDouble() / 1000.0,
                mode = CrossfadeMode.SMART,
                advanced = true
            )
            if (verdict.tier == TransitionTier.DJ_ASSISTED) {
                planned.copy(
                    transitionStyle = TransitionStyle.EQUAL_POWER,
                    incomingPlaybackRate = 1.0,
                    outgoingPlaybackRate = 1.0,
                    phaseLock = false,
                    fadeCurve = FadeCurve.EASE_IN_OUT
                )
            } else {
                planned
            }
        }

        // One setting: "Automix Fade Length". Analysed transitions never fade
        // faster than it, and the no-analysis fallback uses it directly instead
        // of a hard-coded 8 seconds, so every mix is equally smooth.
        val userFadeMs = (SettingsManager.crossfadeDurationSec * 1000L).coerceAtLeast(2000L)
        val rawFadeMs = if (!isPlainFallback) {
            val plannedFadeMs = (plan.fadeSeconds * 1000.0).toLong()
            maxOf(plannedFadeMs, userFadeMs)
        } else {
            userFadeMs
        }

        val fadeMs = rawFadeMs.coerceAtMost((durationMs / 2).coerceAtLeast(1000L))
        val safeDurationMs = durationMs.coerceAtLeast(1L)
        val contentEndMs = if (analysis.contentEndTime > 0.0) {
            (analysis.contentEndTime * 1000.0).toLong().coerceIn(fadeMs + 1000L, safeDurationMs)
        } else {
            safeDurationMs
        }
        val targetTriggerMs = (contentEndMs - fadeMs).coerceAtLeast(0L)

        // Snap triggerMs to the nearest phrase boundary downbeat on the beat grid
        val triggerMs = if (analysis.downbeats.isNotEmpty()) {
            val candidateDownbeats = analysis.downbeats
                .map { (it * 1000.0).toLong() }
                .filter { d -> d <= targetTriggerMs && (d + fadeMs) <= safeDurationMs }
            val phraseDownbeats = analysis.downbeats.indices
                .filter { it % 4 == 0 }
                .map { (analysis.downbeats[it] * 1000.0).toLong() }
                .filter { d -> d <= targetTriggerMs && (d + fadeMs) <= safeDurationMs }

            phraseDownbeats.lastOrNull() ?: candidateDownbeats.lastOrNull() ?: targetTriggerMs
        } else {
            targetTriggerMs
        }

        val startCueMs = if (nextAnalysis.firstBeat > 0.0) {
            (nextAnalysis.firstBeat * 1000.0).toLong()
        } else 0L

        val clampedRate = if (verdict.tier == TransitionTier.BEATMATCHED) {
            // Use the same clamping bounds as the CrossfadeController to
            // avoid mismatches between the planned beat-match rate and the
            // controller's applied playbackParameters.
            plan.incomingPlaybackRate.coerceIn(0.92, 1.08)
        } else {
            1.0
        }
        val finalPlan = plan.copy(
            incomingPlaybackRate = clampedRate,
            fadeSeconds = fadeMs / 1000.0
        )

        return AutomixSchedule(
            plan = finalPlan,
            fadeMs = fadeMs,
            triggerMs = triggerMs,
            startCueMs = startCueMs
        )
    }

    fun evaluateAndLog(
        context: Context?,
        activeTrack: Track?,
        nextTrack: Track? = null,
        showToast: Boolean = true
    ): AutomixSchedule? {
        if (!SettingsManager.isAutomixEnabled || activeTrack == null) return null

        val targetNext = nextTrack ?: QueueManager.currentQueue.getOrNull(QueueManager.currentIndex + 1)

        val currentAnalysis = analyzeTrack(activeTrack)
        val nextAnalysis = analyzeTrack(targetNext)

        val schedule = buildSchedule(
            analysis = currentAnalysis,
            nextAnalysis = nextAnalysis,
            currentTrackInfo = TransitionTrackInfo(activeTrack.id, activeTrack.durationMs),
            nextTrackInfo = TransitionTrackInfo(targetNext?.id ?: "upcoming", targetNext?.durationMs ?: 200000L),
            durationMs = activeTrack.durationMs.coerceAtLeast(200000L)
        )

        val targetName = targetNext?.title ?: "Next Track"
        val rateStr = String.format(Locale.US, "%.2fx", schedule.plan.incomingPlaybackRate)
        val logMsg = "⚡ AUTOMIX SCHEDULE: '${activeTrack.title}' ➔ '$targetName' | Style: ${schedule.plan.transitionStyle} | Fade: ${schedule.fadeMs}ms | Trigger: ${schedule.triggerMs}ms | Rate: $rateStr"

        runCatching { Log.i(TAG, logMsg) }

        if (showToast && context != null && targetNext != null) {
            val toastMsg = "⚡ Automix: ${schedule.plan.transitionStyle.name.replace("_", " ")} (${schedule.fadeMs / 1000}s Fade • $rateStr)"
            Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()
        }

        return schedule
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\automix\AutomixEngine.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\automix\AutomixModels.kt =====
package com.deep.musicplayer.automix

enum class TransitionStyle {
    EQUAL_POWER,
    DJ_BLEND,
    DJ_FILTER
}

enum class FilterTransitionVariant {
    SWEEP,
    ECHO_RIDE,
    PASS_THROUGH,
    LOW_PASS,
    HIGH_PASS,
    BAND_PASS;

    companion object {
        val entries: List<FilterTransitionVariant> = values().toList()
    }
}

enum class CrossfadeMode {
    SMART,
    MANUAL,
    OFF
}

data class EnergySample(
    val time: Double,
    val energy: Double
)

data class MixCandidate(
    val time: Double,
    val weight: Double,
    val type: String
)

data class TransitionTrackInfo(
    val trackId: String,
    val durationMs: Long
)

data class TrackAnalysis(
    val status: String = STATUS_READY,
    val trackId: String,
    val duration: Double,
    val bpm: Double = 120.0,
    val beatInterval: Double = 60.0 / bpm,
    val beatConfidence: Double = 0.9,
    val downbeats: List<Double> = emptyList(),
    val phraseBoundaries: List<Double> = emptyList(),
    val firstBeat: Double = 0.5,
    val key: String = "C major",
    val keyConfidence: Double = 0.9,
    val audibleStartTime: Double = 0.5,
    val contentEndTime: Double = duration - 2.0,
    val mixInTime: Double = 0.5,
    val mixInCandidates: List<MixCandidate> = emptyList(),
    val energyCurve: List<EnergySample> = emptyList(),
    val vocalProbability: Double = 0.0,
    val vocalActivityMask: List<Double> = emptyList()
) {
    companion object {
        const val STATUS_READY = "READY"
        const val STATUS_PENDING = "PENDING"
    }
}

fun TrackAnalysis.trusted(): Boolean =
    status == TrackAnalysis.STATUS_READY && beatConfidence >= 0.5 && keyConfidence >= 0.5

data class TransitionPlan(
    val transitionStyle: TransitionStyle,
    val filterVariant: FilterTransitionVariant = FilterTransitionVariant.SWEEP,
    val incomingPlaybackRate: Double = 1.0,
    val outgoingPlaybackRate: Double = 1.0,
    val fadeSeconds: Double = 8.0,
    val echoSeconds: Double = 0.0,
    val vocalOverlap: Double = 0.0,
    val transitionEnd: Double = 0.0,
    val incomingCueTime: Double = 0.0,
    val beatSeconds: Double = 0.5,
    val phaseLock: Boolean = false,
    val fadeCurve: FadeCurve = FadeCurve.EASE_IN_OUT
)

fun echoTailSeconds(echoSeconds: Double): Double {
    return if (echoSeconds > 0) echoSeconds * 4.0 else 0.0
}

/** Volume / rate envelope curve for a crossfade. */
enum class FadeCurve {
    LINEAR,
    EASE_IN_OUT,
}

/**
 * Smoothstep ease-in-out. Zero derivative at both endpoints, so a volume or
 * rate driven by it starts and stops without a corner (no audible click or
 * pitch tap at the fade boundaries).
 */
fun easeInOut(t: Double): Double {
    val x = t.coerceIn(0.0, 1.0)
    return x * x * (3.0 - 2.0 * x)
}

===== END FILE: app\src\main\java\com\deep\musicplayer\automix\AutomixModels.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\automix\AutomixQueuePlanner.kt =====
package com.deep.musicplayer.automix

import com.deep.musicplayer.Track

object AutomixQueuePlanner {

    data class SelectedCandidate(
        val track: Track,
        val originalIndex: Int,
        val score: AutomixMatchScore
    )

    /**
     * Finds the best matching candidate track from [upcomingCandidates] for the given [currentTrack].
     * Includes a slight position preference so candidates closer to the top of the queue are chosen if scores are very close.
     */
    fun selectBestNextTrack(
        currentTrack: Track,
        upcomingCandidates: List<Track>
    ): SelectedCandidate? {
        if (upcomingCandidates.isEmpty()) return null
        if (upcomingCandidates.size == 1) {
            val candidate = upcomingCandidates.first()
            val currentAnalysis = AutomixEngine.getOrEstimateAnalysis(currentTrack)
            val candidateAnalysis = AutomixEngine.getOrEstimateAnalysis(candidate)
            val score = AutomixCompatibilityAnalyzer.scoreTransition(currentAnalysis, candidateAnalysis)
            return SelectedCandidate(candidate, 0, score)
        }

        val currentAnalysis = AutomixEngine.getOrEstimateAnalysis(currentTrack)
        var bestCandidate: SelectedCandidate? = null
        var maxEffectiveScore = -1.0

        for ((index, candidate) in upcomingCandidates.withIndex()) {
            val candidateAnalysis = AutomixEngine.getOrEstimateAnalysis(candidate)
            val matchScore = AutomixCompatibilityAnalyzer.scoreTransition(currentAnalysis, candidateAnalysis)

            // Apply slight index decay penalty (0.5% per position) so nearby queue items win ties
            val indexPenalty = index * 0.005
            val effectiveScore = (matchScore.totalScore - indexPenalty).coerceAtLeast(0.0)

            if (effectiveScore > maxEffectiveScore) {
                maxEffectiveScore = effectiveScore
                bestCandidate = SelectedCandidate(
                    track = candidate,
                    originalIndex = index,
                    score = matchScore
                )
            }
        }

        return bestCandidate
    }

    /**
     * Sorts [upcomingCandidates] into an optimal DJ Automix playlist sequence starting from [currentTrack].
     * Uses a greedy nearest-neighbor DJ path algorithm based on BPM & Harmonic Key compatibility.
     */
    fun sortUpcomingQueueForAutomix(
        currentTrack: Track,
        upcomingCandidates: List<Track>
    ): List<Track> {
        if (upcomingCandidates.size <= 1) return upcomingCandidates

        val remaining = upcomingCandidates.toMutableList()
        val sortedSequence = ArrayList<Track>(upcomingCandidates.size)
        var referenceTrack = currentTrack

        while (remaining.isNotEmpty()) {
            val bestNext = selectBestNextTrack(referenceTrack, remaining)
            if (bestNext == null) {
                sortedSequence.addAll(remaining)
                break
            }

            sortedSequence.add(bestNext.track)
            remaining.remove(bestNext.track)
            referenceTrack = bestNext.track
        }

        return sortedSequence
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\automix\AutomixQueuePlanner.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\automix\AutoMixVisualFeed.kt =====
package com.deep.musicplayer.automix

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AutoMixVisualPhase {
    ARMED,
    MIXING,
    COMPLETED,
    CANCELLED
}

data class AutoMixVisualTrack(
    val id: String,
    val title: String,
    val artist: String,
    val artworkUrl: String?
)

data class AutoMixArtworkWindow(
    val startSeconds: Double,
    val endSeconds: Double
)

object AutoMixArtworkTuning {
    const val MIN_WINDOW_SECONDS = 2.0

    fun windowAfter(swap: Double, end: Double, elapsed: Double): AutoMixArtworkWindow? {
        val duration = end - swap
        if (duration < MIN_WINDOW_SECONDS) return null
        return AutoMixArtworkWindow(
            startSeconds = swap,
            endSeconds = end
        )
    }
}

data class AutoMixVisualState(
    val generation: Long,
    val outgoing: AutoMixVisualTrack,
    val incoming: AutoMixVisualTrack,
    val phase: AutoMixVisualPhase = AutoMixVisualPhase.ARMED,
    val audioSeconds: Double = 0.0,
    val overlapStartSeconds: Double = 0.0,
    val swapSeconds: Double? = null,
    val artworkWindow: AutoMixArtworkWindow? = null,
    val artworkProgress: Float = 0f,
    val sampledAtNanos: Long = System.nanoTime()
) {
    val mixActive: Boolean get() = phase == AutoMixVisualPhase.MIXING || phase == AutoMixVisualPhase.COMPLETED
}

/** Main-thread writer shared by the playback service and the in-process player host. */
object AutoMixVisualFeed {
    private val mutableState = MutableStateFlow<AutoMixVisualState?>(null)
    val state: StateFlow<AutoMixVisualState?> = mutableState.asStateFlow()
    private var generation = 0L
    private var armedAtMs = 0L

    fun arm(outgoing: AutoMixVisualTrack, incoming: AutoMixVisualTrack): Long {
        val id = ++generation
        armedAtMs = SystemClock.elapsedRealtime()
        mutableState.value = AutoMixVisualState(id, outgoing, incoming)
        return id
    }

    fun pending(id: Long?): AutoMixVisualState? = mutableState.value?.takeIf {
        it.generation == id && (it.mixActive || it.phase == AutoMixVisualPhase.ARMED)
    }

    fun start(id: Long?, audioSeconds: Double) {
        val previous = pending(id) ?: return
        if (previous.mixActive) return
        mutableState.value = previous.copy(
            phase = AutoMixVisualPhase.MIXING,
            overlapStartSeconds = 0.0,
            audioSeconds = audioSeconds,
            sampledAtNanos = System.nanoTime(),
        )
    }

    fun swap(id: Long?, audioSeconds: Double, endSeconds: Double) {
        val previous = pending(id)?.takeIf { it.mixActive } ?: return
        val at = maxOf(previous.audioSeconds, audioSeconds)
        mutableState.value = previous.copy(
            audioSeconds = at,
            swapSeconds = at,
            artworkWindow = windowAfter(at, endSeconds),
            sampledAtNanos = System.nanoTime(),
        )
    }

    private fun windowAfter(swap: Double, end: Double): AutoMixArtworkWindow? =
        AutoMixArtworkTuning.windowAfter(swap, end, (SystemClock.elapsedRealtime() - armedAtMs) / 1000.0)

    fun advance(id: Long?, audioSeconds: Double, endSeconds: Double) {
        val previous = pending(id)?.takeIf { it.mixActive } ?: return
        val at = maxOf(previous.audioSeconds, audioSeconds)
        val window = previous.artworkWindow?.let {
            when {
                previous.artworkProgress >= 1f || it.endSeconds <= endSeconds -> it
                previous.artworkProgress == 0f && at <= it.startSeconds -> windowAfter(at, endSeconds)
                endSeconds - it.startSeconds >= AutoMixArtworkTuning.MIN_WINDOW_SECONDS ->
                    it.copy(endSeconds = endSeconds)
                else -> null
            }
        }
        val progress = if (window == null) 0f else maxOf(
            previous.artworkProgress,
            ((at - window.startSeconds) / (window.endSeconds - window.startSeconds)).coerceIn(0.0, 1.0).toFloat(),
        )
        mutableState.value = previous.copy(
            audioSeconds = at,
            artworkWindow = window,
            artworkProgress = progress,
            sampledAtNanos = System.nanoTime(),
        )
    }

    fun complete(id: Long?) {
        val previous = pending(id) ?: return
        if (!previous.mixActive || previous.swapSeconds == null) {
            cancel(id)
            return
        }
        mutableState.value = previous.copy(phase = AutoMixVisualPhase.COMPLETED)
    }

    fun cancel(id: Long? = mutableState.value?.generation) {
        val previous = pending(id) ?: return
        mutableState.value = previous.copy(
            phase = AutoMixVisualPhase.CANCELLED,
            artworkWindow = null,
            artworkProgress = 0f,
        )
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\automix\AutoMixVisualFeed.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\automix\BestPartAutomixManager.kt =====
package com.deep.musicplayer.automix

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.deep.musicplayer.BestPartCalculator
import com.deep.musicplayer.BestPartStart
import com.deep.musicplayer.LrcLine
import com.deep.musicplayer.LyricsRepository
import com.deep.musicplayer.QueueManager
import com.deep.musicplayer.SettingsManager
import com.deep.musicplayer.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object BestPartAutomixManager {

    /** Whether Best Part Automix mode is active. */
    var isBestPartAutomixActive by mutableStateOf(false)

    /** Pre-lead time before the best part peak (5 seconds). */
    const val PRE_LEAD_MS = 5_000L

    /** Post-lead time after the best part peak (5 seconds). */
    const val POST_LEAD_MS = 5_000L

    /** Default peak snippet duration (20 seconds). */
    const val DEFAULT_SNIPPET_DURATION_MS = 20_000L

    /** Crossfade transition duration (5 seconds). */
    const val CROSSFADE_FADE_MS = 5_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var startJob: Job? = null

    fun startBestPartAutomix(tracks: List<Track>, startIndex: Int = 0, onPlay: (List<Track>, Int) -> Unit) {
        isBestPartAutomixActive = true
        SettingsManager.toggleAutomix(true)
        startJob?.cancel()

        startJob = scope.launch {
            val activeTrack = tracks.getOrNull(startIndex)
            val ordered = if (tracks.size >= 3 && activeTrack != null) {
                val remaining = tracks.filterIndexed { idx, _ -> idx != startIndex }.toMutableList()
                val result = mutableListOf(activeTrack)
                var current = activeTrack

                while (remaining.isNotEmpty()) {
                    val currentAnalysis = AutomixEngine.getOrEstimateAnalysis(current)
                    val bestMatch = remaining.maxByOrNull { candidate ->
                        val candidateAnalysis = AutomixEngine.getOrEstimateAnalysis(candidate)
                        AutomixCompatibilityAnalyzer.scoreTransition(currentAnalysis, candidateAnalysis).totalScore
                    } ?: remaining.first()

                    result.add(bestMatch)
                    remaining.remove(bestMatch)
                    current = bestMatch
                }
                result
            } else {
                tracks
            }

            withContext(Dispatchers.Main) {
                QueueManager.setQueue(ordered, 0)
                onPlay(ordered, 0)
            }
        }
    }

    fun stopBestPartAutomix() {
        startJob?.cancel()
        startJob = null
        isBestPartAutomixActive = false
    }

    /**
     * Resolves start cue point (5s before best part) and snippet duration
     * for [track] using InnerTube heatmap if available.
     */
    suspend fun getBestPartCueAndDuration(track: Track): Pair<Long, Long> = withContext(Dispatchers.IO) {
        val lines: List<LrcLine> = runCatching {
            LyricsRepository.getSyncedLyrics(track.title, track.artist)
        }.getOrDefault(emptyList())

        val bestStart: BestPartStart = BestPartCalculator.resolveAndCalculate(track, lines)
        val startCueMs = (bestStart.startMs - PRE_LEAD_MS).coerceAtLeast(0L)
        val snippetDurationMs = calculateSnippetDuration(track, bestStart)

        Pair(startCueMs, snippetDurationMs)
    }

    private fun calculateSnippetDuration(track: Track, bestStart: BestPartStart): Long {
        val durationMs = track.durationMs
        if (durationMs <= 0L || durationMs > 30_000L) {
            val basePeakMs = when (bestStart.source) {
                BestPartStart.Source.HEATMAP -> 22_000L
                BestPartStart.Source.LYRICS -> 20_000L
                BestPartStart.Source.FALLBACK -> DEFAULT_SNIPPET_DURATION_MS
            }
            val totalSnippetMs = PRE_LEAD_MS + basePeakMs + POST_LEAD_MS
            return if (durationMs > 0L) {
                totalSnippetMs.coerceAtMost((durationMs - bestStart.startMs + PRE_LEAD_MS).coerceAtLeast(12_000L))
            } else {
                totalSnippetMs
            }
        }
        return durationMs
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\automix\BestPartAutomixManager.kt =====

