package com.deep.musicplayer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

object RecommendationEngine {

    suspend fun getPersonalizedSuggestions(): List<Track> = coroutineScope {
        val recentTracks: List<Track> = RecentlyPlayedManager.recentlyPlayedTracks.toList()
        val likedTracksList: List<Track> = LikedSongsManager.likedTracks.value

        val allUserTracks = recentTracks + likedTracksList

        val userArtists = allUserTracks
            .map { it.artist }
            .filter { it.isNotBlank() && it != "Unknown Artist" && it != "Various Artists" }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key }
            .take(4)

        if (userArtists.isEmpty()) {
            return@coroutineScope MusicRepository.getTrendingTracks()
        }

        val suggestedTracks = mutableListOf<Track>()

        val deferreds = userArtists.map { artist ->
            async(Dispatchers.IO) {
                MusicRepository.search("$artist Hits")
            }
        }

        val results = deferreds.awaitAll()
        results.forEach { trackList ->
            suggestedTracks.addAll(trackList.take(6))
        }

        val recentIds = recentTracks.map { it.id }.toSet()
        val filtered = suggestedTracks.filter { it.id !in recentIds }.distinctBy { it.id }.shuffled()

        if (filtered.isNotEmpty()) {
            filtered.take(20)
        } else {
            suggestedTracks.distinctBy { it.id }.shuffled().take(20)
        }
    }

    suspend fun generateArtistRadio(artistName: String): List<Track> = coroutineScope {
        val reqCatalog = async(Dispatchers.IO) { MusicRepository.getArtistCatalog(artistName) }
        val catalog = reqCatalog.await()

        val radioTracks = mutableListOf<Track>()
        radioTracks.addAll(catalog.topSongs)

        if (catalog.similarArtists.isNotEmpty()) {
            val similarDeferreds = catalog.similarArtists.take(4).map { simArtist ->
                async(Dispatchers.IO) {
                    MusicRepository.search("${simArtist.name} Hits")
                }
            }
            val simResults = similarDeferreds.awaitAll()
            simResults.forEach { list ->
                radioTracks.addAll(list.take(5))
            }
        }

        radioTracks.distinctBy { it.id }.shuffled()
    }
}