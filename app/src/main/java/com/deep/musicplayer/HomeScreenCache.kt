package com.deep.musicplayer

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

object HomeScreenCache {
    var featuredAlbums by mutableStateOf<List<Album>>(emptyList())
    var spotifyPlaylists by mutableStateOf<List<Album>>(emptyList())
    var usHitsPlaylists by mutableStateOf<List<Album>>(emptyList())
    var bollywoodPlaylists by mutableStateOf<List<Album>>(emptyList())
    var punjabiPlaylists by mutableStateOf<List<Album>>(emptyList())
    var usaPopPlaylists by mutableStateOf<List<Album>>(emptyList())
    var popPlaylists by mutableStateOf<List<Album>>(emptyList())
    var hipHopPlaylists by mutableStateOf<List<Album>>(emptyList())
    var trendingTracks by mutableStateOf<List<Track>>(emptyList())
    var isInitialized by mutableStateOf(false)

    private val NON_HINDI_REGEX = Regex("(?i)\\b(telugu|tamil|bengali|kannada|malayalam|marathi|bhojpuri|gujarati|odia|punjabi|sandalwood|kollywood|tollywood)\\b")
    private val PRE_2010_REGEX = Regex("(?i)\\b(90s|80s|70s|60s|199\\d|198\\d|197\\d)\\b")

    suspend fun refresh(forceNew: Boolean = false) = coroutineScope {
        if (!forceNew && isInitialized && featuredAlbums.isNotEmpty()) {
            return@coroutineScope
        }

        // Pre-populate instant default fallbacks so Home Screen never hangs on 0-byte network or geo-blocked IPs
        val defaultUS = MusicRepository.getUSPlaylists("Pop")
        if (usHitsPlaylists.isEmpty()) {
            usHitsPlaylists = defaultUS
        }
        if (featuredAlbums.isEmpty()) {
            featuredAlbums = defaultUS
        }

        try {
            // 1. Featured Playlists: Today's Global Hits & Global Top 100 Charts
            val globalHitsDeferred = async(Dispatchers.IO) {
                withTimeoutOrNull(3500L) {
                    YouTubeRepository.searchPlaylists("Today's Global Hits 2025") + YouTubeRepository.searchPlaylists("YouTube Music Today's Top Hits")
                } ?: emptyList()
            }

            val newerUsDeferred = async(Dispatchers.IO) {
                withTimeoutOrNull(3500L) {
                    iTunesRepository.getAppleMusicGlobalTop100()
                } ?: emptyList()
            }

            val oldBollyDeferred = async(Dispatchers.IO) {
                withTimeoutOrNull(3500L) {
                    YouTubeRepository.searchPlaylists("Old Hindi Romance Gold Kishore Lata") + YouTubeRepository.searchPlaylists("Classic Old Bollywood Retro Hits")
                } ?: emptyList()
            }

            val featuredStaticDeferred = async(Dispatchers.IO) {
                withTimeoutOrNull(3500L) {
                    MusicRepository.getFeaturedAlbums()
                } ?: emptyList()
            }

            // 2. US Billboard & Hip-Hop Hits: Strictly Post-2010 (2010-2026), NO 90s
            val usBillboardDeferred = async(Dispatchers.IO) {
                withTimeoutOrNull(3500L) {
                    YouTubeRepository.searchPlaylists("Billboard Hot 100 2024 2025")
                } ?: emptyList()
            }

            val usHipHopDeferred = async(Dispatchers.IO) {
                withTimeoutOrNull(3500L) {
                    YouTubeRepository.searchPlaylists("US Rap Hip Hop 2020 2026")
                } ?: emptyList()
            }

            val usPopRisingDeferred = async(Dispatchers.IO) {
                withTimeoutOrNull(3500L) {
                    YouTubeRepository.searchPlaylists("US Pop Rising Top Hits 2024")
                } ?: emptyList()
            }

            val tracksDeferred = async(Dispatchers.IO) {
                withTimeoutOrNull(3500L) {
                    MusicRepository.getTrendingTracks()
                } ?: emptyList()
            }

            val bollywoodDeferred = async(Dispatchers.IO) {
                withTimeoutOrNull(3500L) { MusicRepository.getGenrePlaylists("Bollywood") } ?: emptyList()
            }
            val punjabiDeferred = async(Dispatchers.IO) {
                withTimeoutOrNull(3500L) { MusicRepository.getGenrePlaylists("Punjabi") } ?: emptyList()
            }
            val usaPopDeferred = async(Dispatchers.IO) {
                withTimeoutOrNull(3500L) { MusicRepository.getGenrePlaylists("USA Pop") } ?: emptyList()
            }
            val popDeferred = async(Dispatchers.IO) {
                withTimeoutOrNull(3500L) { MusicRepository.getGenrePlaylists("Pop") } ?: emptyList()
            }
            val hipHopDeferred = async(Dispatchers.IO) {
                withTimeoutOrNull(3500L) { MusicRepository.getGenrePlaylists("Hip-Hop") } ?: emptyList()
            }

            val globalHits = globalHitsDeferred.await()
            val newerUs = newerUsDeferred.await()
            val oldBolly = oldBollyDeferred.await().filter { !("${it.title} ${it.artist}").lowercase().contains(NON_HINDI_REGEX) }.shuffled()
            val featuredStatic = featuredStaticDeferred.await().filter { !("${it.title} ${it.artist}").lowercase().contains(NON_HINDI_REGEX) }

            // Wrap newerUs tracks as Album cards for US Global Hits
            val usGlobalAlbum = if (newerUs.isNotEmpty()) {
                Album(
                    id = "us_global_top_100_home",
                    title = "Apple Music Top 100 Global",
                    artist = "Official World Top Chart",
                    coverUrl = newerUs.first().thumbnailUrl,
                    tracks = newerUs
                )
            } else null

            // Combine for Featured Playlists (Today's Global Hits + Global Top 100)
            val mixedFeatured = mutableListOf<Album>()
            if (globalHits.isNotEmpty()) mixedFeatured.addAll(globalHits.take(12))
            if (featuredStatic.isNotEmpty()) mixedFeatured.addAll(featuredStatic.take(4))
            if (usGlobalAlbum != null) mixedFeatured.add(usGlobalAlbum)
            if (oldBolly.isNotEmpty()) mixedFeatured.addAll(oldBolly.take(2))

            // Post-2010 US Billboard & Hip-Hop Playlists (No 90s)
            val usBillboard = usBillboardDeferred.await()
            val usHipHop = usHipHopDeferred.await()
            val usPopRising = usPopRisingDeferred.await()

            val combinedUsHits = (usBillboard + usHipHop + usPopRising + defaultUS)
                .filter { alb ->
                    val text = "${alb.title} ${alb.artist}".lowercase()
                    !text.contains(PRE_2010_REGEX) && !alb.id.contains("90s")
                }
                .distinctBy { it.id }
                .shuffled()

            val tracks = tracksDeferred.await()
            val bollywood = bollywoodDeferred.await()
            val punjabi = punjabiDeferred.await()
            val usaPop = usaPopDeferred.await()
            val pop = popDeferred.await()
            val hipHop = hipHopDeferred.await()

            withContext(Dispatchers.Main) {
                if (mixedFeatured.isNotEmpty()) featuredAlbums = mixedFeatured.distinctBy { it.id }.shuffled()
                if (globalHits.isNotEmpty()) spotifyPlaylists = globalHits.take(10)
                if (combinedUsHits.isNotEmpty()) usHitsPlaylists = combinedUsHits
                if (bollywood.isNotEmpty()) bollywoodPlaylists = bollywood
                if (punjabi.isNotEmpty()) punjabiPlaylists = punjabi
                if (usaPop.isNotEmpty()) usaPopPlaylists = usaPop
                if (pop.isNotEmpty()) popPlaylists = pop
                if (hipHop.isNotEmpty()) hipHopPlaylists = hipHop
                if (tracks.isNotEmpty()) trendingTracks = tracks.shuffled()
            }
        } catch (e: Exception) {
            Log.e("HomeScreenCache", "Refresh error: ${e.message}", e)
        } finally {
            withContext(Dispatchers.Main) {
                // ALWAYS set isInitialized = true so Home Screen NEVER hangs in skeleton shimmer
                isInitialized = true
            }
        }
    }
}
